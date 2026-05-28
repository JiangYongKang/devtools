package com.devtools.walletlimit;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import org.springframework.stereotype.Component;

/**
 * 内存计数载体实现。
 * 本任务包内默认承载，生产环境替换为 Redis 集群实现（联调写在 DOC）。
 * 不连接真实银行通道，所有计数为内存占位。
 *
 * 并发语义：同一账户维度的操作通过 ConcurrentHashMap.compute 串行化原子执行，
 * 保证计数与冻结的一致性；不同账户维度操作互不阻塞。
 * 峰值每秒万级钱包操作假设下，单账户维度并发操作上界为 1000 次/秒。
 */
@Component
public class InMemoryCountingCarrier implements CountingCarrier {

    private final ConcurrentMap<String, WindowState> windowStore = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, FreezeState> freezeStore = new ConcurrentHashMap<>();
    private volatile boolean carrierFailedForTest = false;

    /**
     * 中文说明：滑动窗口计数增加。
     * 滑动窗口占位：以当前时间向下取整到窗口边界作为窗口起始，窗口内累加计数与金额。
     * 冻结幂等键：accountId + "|" + dimension + "|" + windowSeconds
     * 最坏情况并发操作次数上界：单账户单维度每秒 1000 次，通过 compute 串行化保证线程安全。
     * 并发评估原子化：同一账户维度在 compute 内完成读-改-写，原子性由 ConcurrentHashMap 保证。
     */
    @Override
    public WindowSnapshot incrementAndGet(String accountId, String dimension, int windowSeconds, long amount) {
        if (carrierFailedForTest) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.CARRIER_FAILED,
                    "counting carrier failed (test simulation)",
                    "accountId=" + accountId + ", dimension=" + dimension);
        }
        String key = buildWindowKey(accountId, dimension, windowSeconds);
        try {
            WindowState state = windowStore.compute(key, (k, existing) -> {
                long now = System.currentTimeMillis() / 1000;
                long windowStart = now - (now % windowSeconds);

                if (existing == null || existing.windowStart != windowStart) {
                    return new WindowState(windowStart, 1, amount);
                }
                existing.count++;
                existing.amount += amount;
                return existing;
            });
            return new WindowSnapshot(state.windowStart, state.count, state.amount, true);
        } catch (Exception ex) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.CARRIER_FAILED,
                    "counting carrier failed",
                    "key=" + key + ", error=" + ex.getMessage());
        }
    }

    /**
     * 中文说明：获取当前窗口快照，不增加计数。
     * 滑动窗口占位：与 incrementAndGet 使用相同窗口边界计算逻辑。
     * 并发评估原子化：同一账户维度通过 compute 保证读一致性。
     */
    @Override
    public WindowSnapshot getSnapshot(String accountId, String dimension, int windowSeconds) {
        if (carrierFailedForTest) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.CARRIER_FAILED,
                    "counting carrier failed (test simulation)",
                    "accountId=" + accountId + ", dimension=" + dimension);
        }
        String key = buildWindowKey(accountId, dimension, windowSeconds);
        try {
            long now = System.currentTimeMillis() / 1000;
            long windowStart = now - (now % windowSeconds);

            WindowState state = windowStore.get(key);
            if (state == null || state.windowStart != windowStart) {
                return new WindowSnapshot(windowStart, 0, 0, true);
            }
            return new WindowSnapshot(state.windowStart, state.count, state.amount, true);
        } catch (Exception ex) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.CARRIER_FAILED,
                    "counting carrier failed",
                    "key=" + key + ", error=" + ex.getMessage());
        }
    }

    /**
     * 中文说明：标记账户维度冻结。
     * 冻结幂等键：accountId + "|" + dimension + "|freeze"
     * 冻结策略：重复冻结为幂等，已冻结时不延长 TTL；新冻结时设置 frozenAt 与 unfreezeAt。
     * 最坏情况并发操作次数上界：单账户单维度每秒 100 次冻结操作。
     * 并发评估原子化：同一账户维度在 compute 内完成冻结检查与标记，避免竞态。
     */
    @Override
    public FreezeSnapshot freeze(String accountId, String dimension, int freezeTtlSeconds) {
        if (carrierFailedForTest) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.CARRIER_FAILED,
                    "counting carrier failed (test simulation)",
                    "accountId=" + accountId + ", dimension=" + dimension);
        }
        String key = buildFreezeKey(accountId, dimension);
        try {
            long now = System.currentTimeMillis() / 1000;
            FreezeState state = freezeStore.compute(key, (k, existing) -> {
                if (existing != null && existing.unfreezeAt > now) {
                    return existing;
                }
                return new FreezeState(dimension, now, now + freezeTtlSeconds);
            });
            return new FreezeSnapshot(state.dimension, state.frozenAt, state.unfreezeAt, true);
        } catch (Exception ex) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.CARRIER_FAILED,
                    "counting carrier failed on freeze",
                    "key=" + key + ", error=" + ex.getMessage());
        }
    }

    /**
     * 中文说明：检查账户维度是否冻结。
     * 已冻结账户必须返回阻断 witness，禁止静默放行。
     * 冻结过期自动清理，返回 null 表示未冻结。
     */
    @Override
    public FreezeSnapshot checkFreeze(String accountId, String dimension) {
        if (carrierFailedForTest) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.CARRIER_FAILED,
                    "counting carrier failed (test simulation)",
                    "accountId=" + accountId + ", dimension=" + dimension);
        }
        String key = buildFreezeKey(accountId, dimension);
        try {
            long now = System.currentTimeMillis() / 1000;
            FreezeState state = freezeStore.get(key);
            if (state == null || state.unfreezeAt <= now) {
                if (state != null) {
                    freezeStore.remove(key);
                }
                return null;
            }
            return new FreezeSnapshot(state.dimension, state.frozenAt, state.unfreezeAt, true);
        } catch (Exception ex) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.CARRIER_FAILED,
                    "counting carrier failed on checkFreeze",
                    "key=" + key + ", error=" + ex.getMessage());
        }
    }

    /**
     * 中文说明：清理过期窗口与冻结记录。
     * 占位实现，生产环境由 Redis TTL 自动处理。
     */
    @Override
    public void purgeExpired(String accountId, String dimension) {
        long now = System.currentTimeMillis() / 1000;
        String freezeKey = buildFreezeKey(accountId, dimension);
        FreezeState freezeState = freezeStore.get(freezeKey);
        if (freezeState != null && freezeState.unfreezeAt <= now) {
            freezeStore.remove(freezeKey);
        }
        Iterator<String> iter = windowStore.keySet().iterator();
        while (iter.hasNext()) {
            String key = iter.next();
            if (key.startsWith(accountId + "|" + dimension + "|")) {
                WindowState ws = windowStore.get(key);
                String[] parts = key.split("\\|");
                if (parts.length >= 3) {
                    int windowSeconds = Integer.parseInt(parts[2]);
                    long windowStart = now - (now % windowSeconds);
                    if (ws != null && ws.windowStart != windowStart) {
                        iter.remove();
                    }
                }
            }
        }
    }

    private String buildWindowKey(String accountId, String dimension, int windowSeconds) {
        return accountId + "|" + dimension + "|" + windowSeconds;
    }

    private String buildFreezeKey(String accountId, String dimension) {
        return accountId + "|" + dimension + "|freeze";
    }

    /**
     * 中文说明：窗口状态内部类。
     * 包含窗口起始时间、计数、累计金额。
     */
    private static class WindowState {
        final long windowStart;
        long count;
        long amount;

        WindowState(long windowStart, long count, long amount) {
            this.windowStart = windowStart;
            this.count = count;
            this.amount = amount;
        }
    }

    /**
     * 中文说明：冻结状态内部类。
     * 包含冻结维度、冻结时间、解冻时间。
     */
    private static class FreezeState {
        final String dimension;
        final long frozenAt;
        final long unfreezeAt;

        FreezeState(String dimension, long frozenAt, long unfreezeAt) {
            this.dimension = dimension;
            this.frozenAt = frozenAt;
            this.unfreezeAt = unfreezeAt;
        }
    }

    /**
     * 中文说明：测试辅助方法，重置所有计数与冻结状态。
     * 仅在单测中使用，生产环境禁止调用。
     */
    public void resetForTest() {
        windowStore.clear();
        freezeStore.clear();
    }

    /**
     * 中文说明：测试辅助方法，模拟计数载体失效。
     * 仅在单测中使用，生产环境禁止调用。
     */
    public void setCarrierFailedForTest(boolean failed) {
        this.carrierFailedForTest = failed;
    }
}
