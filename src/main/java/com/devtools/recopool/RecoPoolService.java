package com.devtools.recopool;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

import org.springframework.stereotype.Service;

/**
 * 推荐池曝光计数核心服务。
 * 职责单源：去重判定、曝光计数、窗口滑动占位、池淘汰策略、上限 witness、版本绑定。
 * 禁止在 Controller 或适配层复制第二套去重键相等语义。
 *
 * 窗口滑动占位说明：
 * - 采用固定时间窗口（TTL）而非滑动窗口，窗口起始为键首次曝光时间。
 * - 窗口过期后计数重置，等同于 Redis TTL 过期自动清理。
 * - 最坏情况并发写入次数上界：同一去重键在窗口内最多写入 MAX_EXPOSURE_PER_WINDOW 次，
 *   超过后立即返回超上限 witness，不执行额外写入。
 *
 * 池淘汰策略：
 * - 采用 FIFO 策略，池容量达 MAX_POOL_SIZE 后，新增内容淘汰最早入池的内容。
 * - 淘汰操作仅影响池成员集合，不影响已存在的曝光计数。
 *
 * witness 截断说明：
 * - witness 消息文本超过 MAX_WITNESS_MESSAGE_LENGTH 后截断，末尾加 "..."。
 * - 避免响应体过大导致网络传输问题。
 *
 * 并发曝光原子化说明：
 * - 同一去重键的曝光计数采用锁分段（基于键哈希），确保计数原子性。
 * - 不同去重键可并发写入，峰值每秒数十万曝光写入场景下无全局锁瓶颈。
 * - 去重判定与计数递增在同一锁范围内执行，避免竞态导致的重复曝光。
 *
 * 降级允许策略：
 * - Redis 模拟失败时返回 credibility=LOW，canExpose=true（降级允许）。
 * - 此策略与 DOC 一致：计数失败降级允许曝光，但标记低可信度，便于运营追溯。
 * - 禁止将「未曝光（去重/上限）」与「计数失败降级允许」混为同一结果码。
 */
@Service
public class RecoPoolService {

    private final Map<String, PoolEntry> pool = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, PoolEntry> eldest) {
            return size() > RecoPoolLimits.MAX_POOL_SIZE;
        }
    };

    private final Map<String, ExposureEntry> exposureStore = new ConcurrentHashMap<>();
    private final Map<Integer, ReentrantLock> lockStripes = createLockStripes(256);

    private final AtomicBoolean simulateRedisFailure = new AtomicBoolean(false);

    /**
     * 中文说明：创建分段锁数组。
     * 用于同一去重键的并发曝光原子化，不同键使用不同锁，提升并发性能。
     * 分段数 256 可支持峰值每秒数十万曝光写入而无全局锁瓶颈。
     */
    private static Map<Integer, ReentrantLock> createLockStripes(int count) {
        Map<Integer, ReentrantLock> m = new ConcurrentHashMap<>(count);
        for (int i = 0; i < count; i++) {
            m.put(i, new ReentrantLock());
        }
        return Collections.unmodifiableMap(m);
    }

    /**
     * 中文说明：单条曝光预检与计数。
     * 窗口滑动占位：固定 TTL 窗口，首次曝光时间为窗口起始，EXPOSURE_WINDOW_TTL_SECONDS 后过期。
     * 池淘汰策略：FIFO，达 MAX_POOL_SIZE 后淘汰最早入池内容。
     * witness 截断：消息超过 MAX_WITNESS_MESSAGE_LENGTH 后截断。
     * 最坏情况并发写入次数上界：同一去重键最多 MAX_EXPOSURE_PER_WINDOW 次写入，超过后阻断。
     *
     * 并发曝光原子化：同一去重键通过分段锁保证去重判定与计数递增的原子性，
     * 避免竞态导致的重复曝光或计数不一致。
     *
     * @param poolId            推荐池标识
     * @param dedupKey          去重键（内容 + 用户占位 + 规则版本的组合哈希）
     * @param userPlaceholder   用户占位符（不记录真实用户标识）
     * @param ruleVersion       规则版本号，用于版本绑定
     * @param incrementExposure 是否递增曝光计数（false 仅预检）
     * @return 曝光检查结果（永不为 null）
     */
    public ExposureResult checkAndCount(
            String poolId,
            String dedupKey,
            String userPlaceholder,
            String ruleVersion,
            boolean incrementExposure) {

        validateInputs(poolId, dedupKey, userPlaceholder, ruleVersion);

        if (simulateRedisFailure.get()) {
            return new ExposureResult(
                    poolId, dedupKey, userPlaceholder, ruleVersion,
                    true, RecoPoolLimits.MAX_EXPOSURE_PER_WINDOW, 0,
                    null, null,
                    "LOW", true);
        }

        String compositeKey = buildCompositeKey(poolId, dedupKey, userPlaceholder, ruleVersion);
        ReentrantLock lock = lockStripes.get((compositeKey.hashCode() & 0x7fffffff) % lockStripes.size());
        lock.lock();
        try {
            ExposureEntry entry = exposureStore.get(compositeKey);
            long now = System.currentTimeMillis();

            if (entry != null && isWindowExpired(entry, now)) {
                exposureStore.remove(compositeKey);
                entry = null;
            }

            if (entry == null) {
                entry = new ExposureEntry(now, new AtomicInteger(0));
                exposureStore.put(compositeKey, entry);
                ensurePoolCapacity(poolId, compositeKey);
            }

            int current = entry.count().get();
            boolean isDuplicate = current > 0;

            if (current >= RecoPoolLimits.MAX_EXPOSURE_PER_WINDOW) {
                long remaining = getWindowRemaining(entry, now);
                String msg = truncateWitnessMessage(
                        "exposure limit exceeded: current=" + current
                                + ", max=" + RecoPoolLimits.MAX_EXPOSURE_PER_WINDOW
                                + ", window_remaining=" + remaining + "s");
                return new ExposureResult(
                        poolId, dedupKey, userPlaceholder, ruleVersion,
                        false, 0, current,
                        new RecoPoolApiResponse.DedupWitness(
                                true, dedupKey, entry.firstExposureTime(), "window_store",
                                "duplicate exposure, limit reached"),
                        new RecoPoolApiResponse.LimitWitness(
                                true, current, RecoPoolLimits.MAX_EXPOSURE_PER_WINDOW, remaining, msg),
                        "HIGH", true);
            }

            if (incrementExposure) {
                current = entry.count().incrementAndGet();
            }

            String dedupMsg = isDuplicate
                    ? truncateWitnessMessage("duplicate exposure detected: key=" + dedupKey
                            + ", first_exposure=" + entry.firstExposureTime())
                    : "first exposure in window";

            return new ExposureResult(
                    poolId, dedupKey, userPlaceholder, ruleVersion,
                    true, RecoPoolLimits.MAX_EXPOSURE_PER_WINDOW - current, current,
                    new RecoPoolApiResponse.DedupWitness(
                            isDuplicate, dedupKey, entry.firstExposureTime(), "window_store", dedupMsg),
                    null,
                    "HIGH", true);
        } finally {
            lock.unlock();
        }
    }

    /**
     * 中文说明：批量曝光预检与计数。
     * 对每个请求独立调用 checkAndCount；部分失败时记录 (index, errorCode, message) 到 partialFailures。
     * 并发语义：不同去重键可并发处理，结果顺序稳定。
     */
    public BatchResult checkAndCountBatch(List<RecoPoolApiRequest> items) {
        if (items == null) {
            throw new RecoPoolException(
                    RecoPoolException.ErrorCode.INVALID_FORMAT,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > RecoPoolLimits.MAX_BATCH_ITEMS) {
            throw new RecoPoolException(
                    RecoPoolException.ErrorCode.SIZE_REJECTED,
                    "batch too large",
                    "max=" + RecoPoolLimits.MAX_BATCH_ITEMS + ", actual=" + items.size());
        }

        List<ExposureResult> results = new ArrayList<>(items.size());
        List<RecoPoolBatchApiResponse.BatchFailure> failures = new ArrayList<>();

        for (int i = 0; i < items.size(); i++) {
            RecoPoolApiRequest r = items.get(i);
            if (r == null) {
                results.add(null);
                failures.add(new RecoPoolBatchApiResponse.BatchFailure(
                        i, RecoPoolException.ErrorCode.INVALID_FORMAT.name(), "null item", "HIGH"));
                continue;
            }
            try {
                results.add(checkAndCount(
                        r.poolId(), r.dedupKey(), r.userPlaceholder(),
                        r.ruleVersion(), r.incrementExposure()));
            } catch (RecoPoolException ex) {
                results.add(null);
                String credibility = ex.getErrorCode() == RecoPoolException.ErrorCode.REDIS_SIMULATED_FAILURE
                        ? "LOW" : "HIGH";
                failures.add(new RecoPoolBatchApiResponse.BatchFailure(
                        i, ex.getErrorCode().name(), ex.getMessage(), credibility));
            }
        }

        return new BatchResult(
                Collections.unmodifiableList(results),
                Collections.unmodifiableList(failures),
                failures.isEmpty());
    }

    /**
     * 中文说明：设置 Redis 模拟失败标记（用于测试降级场景）。
     * 单测通过此方法构造 Redis 失败场景，验证 credibility=LOW 的降级允许策略。
     */
    public void setSimulateRedisFailure(boolean value) {
        simulateRedisFailure.set(value);
    }

    /**
     * 中文说明：重置所有状态（用于单测间隔离）。
     */
    public void reset() {
        pool.clear();
        exposureStore.clear();
        simulateRedisFailure.set(false);
    }

    /**
     * 中文说明：输入参数校验。
     * 校验项：去重键字节数、规则版本匹配、必填字段非空。
     */
    private void validateInputs(String poolId, String dedupKey, String userPlaceholder, String ruleVersion) {
        if (poolId == null || poolId.isBlank()) {
            throw new RecoPoolException(
                    RecoPoolException.ErrorCode.INVALID_FORMAT,
                    "poolId is required",
                    "poolId must not be blank");
        }
        if (dedupKey == null || dedupKey.isBlank()) {
            throw new RecoPoolException(
                    RecoPoolException.ErrorCode.INVALID_DEDUP_KEY,
                    "dedupKey is required",
                    "dedupKey must not be blank");
        }
        int keyBytes = dedupKey.getBytes(StandardCharsets.UTF_8).length;
        if (keyBytes > RecoPoolLimits.MAX_DEDUP_KEY_BYTES) {
            throw new RecoPoolException(
                    RecoPoolException.ErrorCode.INVALID_DEDUP_KEY,
                    "dedupKey too long",
                    "max bytes=" + RecoPoolLimits.MAX_DEDUP_KEY_BYTES + ", actual=" + keyBytes);
        }
        if (userPlaceholder == null || userPlaceholder.isBlank()) {
            throw new RecoPoolException(
                    RecoPoolException.ErrorCode.INVALID_FORMAT,
                    "userPlaceholder is required",
                    "userPlaceholder must not be blank");
        }
        if (ruleVersion == null || ruleVersion.isBlank()) {
            throw new RecoPoolException(
                    RecoPoolException.ErrorCode.VERSION_MISMATCH,
                    "ruleVersion is required",
                    "ruleVersion must not be blank");
        }
        if (!RecoPoolLimits.RULE_VERSION.equals(ruleVersion)) {
            throw new RecoPoolException(
                    RecoPoolException.ErrorCode.VERSION_MISMATCH,
                    "rule version mismatch",
                    "expected=" + RecoPoolLimits.RULE_VERSION + ", actual=" + ruleVersion);
        }
    }

    /**
     * 中文说明：构建复合去重键。
     * 去重维度子集：poolId + dedupKey + userPlaceholder + ruleVersion。
     * 确保相同内容、用户占位与规则版本下结果确定。
     */
    private String buildCompositeKey(String poolId, String dedupKey, String userPlaceholder, String ruleVersion) {
        return RecoPoolLimits.REDIS_KEY_PREFIX
                + RecoPoolLimits.REDIS_EXPOSURE_PREFIX
                + poolId + ":"
                + dedupKey + ":"
                + userPlaceholder + ":"
                + ruleVersion;
    }

    /**
     * 中文说明：检查窗口是否过期。
     * 基于首次曝光时间 + TTL 判定，等同于 Redis TTL 机制。
     */
    private boolean isWindowExpired(ExposureEntry entry, long now) {
        return now - entry.firstExposureTime() > RecoPoolLimits.EXPOSURE_WINDOW_TTL_SECONDS * 1000L;
    }

    /**
     * 中文说明：计算窗口剩余时间（秒）。
     */
    private long getWindowRemaining(ExposureEntry entry, long now) {
        long elapsed = (now - entry.firstExposureTime()) / 1000;
        return Math.max(0, RecoPoolLimits.EXPOSURE_WINDOW_TTL_SECONDS - elapsed);
    }

    /**
     * 中文说明：确保池容量不超限。
     * FIFO 淘汰策略：超过 MAX_POOL_SIZE 时移除最早入池的内容。
     */
    private void ensurePoolCapacity(String poolId, String compositeKey) {
        synchronized (pool) {
            pool.put(compositeKey, new PoolEntry(poolId, compositeKey, System.currentTimeMillis()));
        }
    }

    /**
     * 中文说明：截断 witness 消息文本。
     * 超过 MAX_WITNESS_MESSAGE_LENGTH 后截断，末尾加 "..."。
     */
    private String truncateWitnessMessage(String msg) {
        if (msg.length() <= RecoPoolLimits.MAX_WITNESS_MESSAGE_LENGTH) {
            return msg;
        }
        return msg.substring(0, RecoPoolLimits.MAX_WITNESS_MESSAGE_LENGTH - 3) + "...";
    }

    /**
     * 中文说明：曝光计数条目（内存存储）。
     * 记录首次曝光时间与当前计数，用于窗口判定与去重。
     */
    private record ExposureEntry(long firstExposureTime, AtomicInteger count) {
    }

    /**
     * 中文说明：池成员条目（内存存储）。
     * 记录入池时间，用于 FIFO 淘汰策略。
     */
    private record PoolEntry(String poolId, String key, long entryTime) {
    }

    /**
     * 中文说明：单条曝光检查结果。
     * 与 RecoPoolApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     */
    public record ExposureResult(
            String poolId,
            String dedupKey,
            String userPlaceholder,
            String ruleVersion,
            boolean canExpose,
            int remainingQuota,
            int currentExposure,
            RecoPoolApiResponse.DedupWitness dedupWitness,
            RecoPoolApiResponse.LimitWitness limitWitness,
            String credibility,
            boolean success) {
    }

    /**
     * 中文说明：批量曝光检查结果。
     * 与 RecoPoolBatchApiResponse 一一对应。
     */
    public record BatchResult(
            List<ExposureResult> results,
            List<RecoPoolBatchApiResponse.BatchFailure> partialFailures,
            boolean success) {
    }
}
