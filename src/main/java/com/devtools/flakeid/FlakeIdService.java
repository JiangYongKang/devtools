package com.devtools.flakeid;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class FlakeIdService {

    private static final long DEFAULT_WORKER_ID = 0L;
    private static final int DEFAULT_COUNT = 1;

    private static final String ERROR_NULL_REQUEST = "NULL_REQUEST";
    private static final String ERROR_INVALID_WORKER_ID = "INVALID_WORKER_ID";
    private static final String ERROR_INVALID_BATCH_SIZE = "INVALID_BATCH_SIZE";

    private final ConcurrentHashMap<Long, FlakeIdGenerator> generatorCache = new ConcurrentHashMap<>();

    /**
     * 生成雪花ID（单个或批量）。
     *
     * <p>序列耗尽时策略：同毫秒内序列递增至MAX_SEQUENCE后，阻塞至下一毫秒并重置序列；
     * 批量生成时若跨越毫秒边界，自动分配到后续毫秒。
     *
     * <p>回拨容忍窗口：时钟回拨<=CLOCK_BACKOFF_TOLERANCE_MS时自旋等待；超过容忍窗口抛出异常。
     *
     * <p>最坏情况自旋上界：MAX_SPIN_ATTEMPTS次检查后时钟仍未追平，抛出CLOCK_BACKWARD。
     *
     * <p>线程安全：底层生成器使用对象锁，可并发调用；每workerId对应一个生成器实例。
     *
     * <p>每实例序列器单例假设：相同workerId在同一JVM内复用单一生成器实例。
     *
     * @param request 生成请求
     * @return 生成结果
     * @throws FlakeIdException 参数校验失败或时钟回拨不可恢复
     */
    public FlakeIdGenerateResult generate(FlakeIdGenerateRequest request) {
        if (request == null) {
            throw new FlakeIdException(ERROR_NULL_REQUEST, "Request cannot be null");
        }

        long workerId = request.workerId() != null ? request.workerId() : DEFAULT_WORKER_ID;
        int count = request.count() != null ? request.count() : DEFAULT_COUNT;

        validateWorkerId(workerId);
        validateBatchSize(count);

        FlakeIdGenerator generator = getOrCreateGenerator(workerId);

        List<String> ids = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            long id = generator.nextId();
            ids.add(Long.toString(id));
        }

        return new FlakeIdGenerateResult(
                ids,
                workerId,
                count,
                formatTimestamp(FlakeIdConfig.EPOCH),
                FlakeIdConfig.TIMESTAMP_BITS,
                FlakeIdConfig.WORKER_ID_BITS,
                FlakeIdConfig.SEQUENCE_BITS,
                FlakeIdConfig.MAX_SEQUENCE + 1
        );
    }

    /**
     * 解析雪花ID为各组成部分。
     *
     * <p>序列耗尽时策略：不适用，纯解析操作。
     *
     * <p>回拨容忍窗口：不适用。
     *
     * <p>最坏情况自旋上界：不适用。
     *
     * <p>线程安全：纯函数，无状态，线程安全。
     *
     * <p>字符串十进制长度契约：与DOC一致，有效ID长度在[15, 19]字符区间。
     *
     * @param request 解析请求
     * @return 解析结果
     * @throws FlakeIdException ID格式无效或越界
     */
    public FlakeIdParseResult parse(FlakeIdParseRequest request) {
        if (request == null) {
            throw new FlakeIdException(ERROR_NULL_REQUEST, "Request cannot be null");
        }

        FlakeIdParts parts = FlakeIdGenerator.parse(request.id());

        return new FlakeIdParseResult(
                request.id(),
                parts.timestamp(),
                formatTimestamp(parts.timestamp()),
                parts.workerId(),
                parts.sequence(),
                parts.timestamp() - FlakeIdConfig.EPOCH,
                formatTimestamp(FlakeIdConfig.EPOCH),
                FlakeIdConfig.TIMESTAMP_BITS,
                FlakeIdConfig.WORKER_ID_BITS,
                FlakeIdConfig.SEQUENCE_BITS
        );
    }

    /**
     * 获取或创建指定workerId的生成器。
     *
     * <p>序列耗尽时策略：由底层生成器处理。
     *
     * <p>回拨容忍窗口：由底层生成器处理。
     *
     * <p>最坏情况自旋上界：由底层生成器处理。
     *
     * <p>线程安全：使用ConcurrentHashMap保证线程安全。
     *
     * <p>每实例序列器单例假设：相同workerId返回同一生成器实例。
     *
     * @param workerId 机器ID
     * @return 生成器实例
     */
    private FlakeIdGenerator getOrCreateGenerator(long workerId) {
        return generatorCache.computeIfAbsent(workerId, FlakeIdGenerator::new);
    }

    private void validateWorkerId(long workerId) {
        if (workerId < 0 || workerId > FlakeIdConfig.MAX_WORKER_ID) {
            throw new FlakeIdException(ERROR_INVALID_WORKER_ID,
                    "Worker ID must be between 0 and " + FlakeIdConfig.MAX_WORKER_ID);
        }
    }

    private void validateBatchSize(int count) {
        if (count < 1 || count > FlakeIdConfig.MAX_BATCH_SIZE) {
            throw new FlakeIdException(ERROR_INVALID_BATCH_SIZE,
                    "Batch size must be between 1 and " + FlakeIdConfig.MAX_BATCH_SIZE);
        }
    }

    private String formatTimestamp(long timestamp) {
        return Instant.ofEpochMilli(timestamp)
                .atZone(ZoneOffset.UTC)
                .format(DateTimeFormatter.ISO_INSTANT);
    }
}
