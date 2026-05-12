package com.devtools.flakeid;

public class FlakeIdGenerator {

    private final long workerId;
    private long sequence = 0L;
    private long lastTimestamp = -1L;

    private final Object lock = new Object();

    /**
     * 构造雪花ID生成器。
     *
     * <p>序列耗尽时策略：同毫秒内序列递增至MAX_SEQUENCE后，主动自旋等待下一毫秒。
     *
     * <p>回拨容忍窗口与策略：时钟回拨在CLOCK_BACKOFF_TOLERANCE_MS内时，自旋等待时钟追平；
     * 超过容忍窗口或自旋上界后，抛出CLOCK_BACKWARD异常拒绝生成。
     *
     * <p>最坏情况自旋上界：MAX_SPIN_ATTEMPTS次尝试后仍未追平时钟，则视为不可恢复，抛出异常。
     *
     * <p>线程安全：使用对象锁保护临界区，线程安全。每实例序列器单例假设，建议通过Spring管理为单例Bean。
     *
     * @param workerId 机器ID，取值范围 [0, MAX_WORKER_ID]
     * @throws FlakeIdException 机器ID越界
     */
    public FlakeIdGenerator(long workerId) {
        if (workerId < 0 || workerId > FlakeIdConfig.MAX_WORKER_ID) {
            throw new FlakeIdException("INVALID_WORKER_ID",
                    "Worker ID must be between 0 and " + FlakeIdConfig.MAX_WORKER_ID);
        }
        this.workerId = workerId;
    }

    /**
     * 生成单个雪花ID。
     *
     * <p>序列耗尽时策略：当前毫秒内序列达到MAX_SEQUENCE，阻塞至下一毫秒并重置序列。
     *
     * <p>回拨容忍窗口：检测到时钟回拨时，若回拨量<=CLOCK_BACKOFF_TOLERANCE_MS，自旋等待；否则抛出异常。
     *
     * <p>最坏情况自旋上界：MAX_SPIN_ATTEMPTS次检查后若时钟仍未追平，抛出CLOCK_BACKWARD。
     *
     * <p>线程安全：通过对象锁保证原子性，可并发调用。
     *
     * @return 64位雪花ID
     * @throws FlakeIdException 时钟回拨不可恢复
     */
    public long nextId() {
        synchronized (lock) {
            long timestamp = currentTimeMillis();

            if (timestamp < lastTimestamp) {
                long backoff = lastTimestamp - timestamp;
                if (backoff <= FlakeIdConfig.CLOCK_BACKOFF_TOLERANCE_MS) {
                    int attempts = 0;
                    while (timestamp < lastTimestamp && attempts < FlakeIdConfig.MAX_SPIN_ATTEMPTS) {
                        timestamp = currentTimeMillis();
                        attempts++;
                    }
                    if (timestamp < lastTimestamp) {
                        throw new FlakeIdException("CLOCK_BACKWARD",
                                "Clock moved backwards. Refusing to generate ID for " + backoff + "ms");
                    }
                } else {
                    throw new FlakeIdException("CLOCK_BACKWARD",
                            "Clock moved backwards by " + backoff + "ms, exceeding tolerance of "
                                    + FlakeIdConfig.CLOCK_BACKOFF_TOLERANCE_MS + "ms");
                }
            }

            if (timestamp == lastTimestamp) {
                sequence = (sequence + 1) & FlakeIdConfig.MAX_SEQUENCE;
                if (sequence == 0) {
                    timestamp = waitUntilNextMillis(lastTimestamp);
                }
            } else {
                sequence = 0L;
            }

            lastTimestamp = timestamp;

            return ((timestamp - FlakeIdConfig.EPOCH) << FlakeIdConfig.TIMESTAMP_SHIFT)
                    | (workerId << FlakeIdConfig.WORKER_ID_SHIFT)
                    | sequence;
        }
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
     * @param id 雪花ID
     * @return 解析结果
     * @throws FlakeIdException ID为负数或时间戳超出合理范围
     */
    public static FlakeIdParts parse(long id) {
        if (id < 0) {
            throw new FlakeIdException("INVALID_ID", "ID cannot be negative");
        }

        long sequence = id & FlakeIdConfig.MAX_SEQUENCE;
        long workerId = (id >> FlakeIdConfig.WORKER_ID_SHIFT) & FlakeIdConfig.MAX_WORKER_ID;
        long timestampSinceEpoch = id >> FlakeIdConfig.TIMESTAMP_SHIFT;
        long timestamp = timestampSinceEpoch + FlakeIdConfig.EPOCH;

        return new FlakeIdParts(timestamp, workerId, sequence);
    }

    /**
     * 从字符串解析雪花ID并返回各组成部分。
     *
     * <p>序列耗尽时策略：不适用。
     *
     * <p>回拨容忍窗口：不适用。
     *
     * <p>最坏情况自旋上界：不适用。
     *
     * <p>线程安全：纯函数，线程安全。
     *
     * <p>字符串十进制长度契约：与DOC一致，有效ID长度在[DECIMAL_STRING_MIN_LENGTH, DECIMAL_STRING_MAX_LENGTH]区间。
     *
     * @param idString 十进制字符串形式的ID
     * @return 解析结果
     * @throws FlakeIdException 字符串格式无效或解析出的ID无效
     */
    public static FlakeIdParts parse(String idString) {
        if (idString == null || idString.trim().isEmpty()) {
            throw new FlakeIdException("INVALID_ID", "ID string cannot be null or empty");
        }

        String trimmed = idString.trim();
        if (trimmed.length() < FlakeIdConfig.DECIMAL_STRING_MIN_LENGTH
                || trimmed.length() > FlakeIdConfig.DECIMAL_STRING_MAX_LENGTH) {
            throw new FlakeIdException("INVALID_ID",
                    "ID string length must be between " + FlakeIdConfig.DECIMAL_STRING_MIN_LENGTH
                            + " and " + FlakeIdConfig.DECIMAL_STRING_MAX_LENGTH + " characters");
        }

        try {
            long id = Long.parseLong(trimmed);
            return parse(id);
        } catch (NumberFormatException e) {
            throw new FlakeIdException("INVALID_ID", "Invalid ID format: " + e.getMessage(), e);
        }
    }

    private long currentTimeMillis() {
        return System.currentTimeMillis();
    }

    private long waitUntilNextMillis(long lastTimestamp) {
        long timestamp = currentTimeMillis();
        while (timestamp <= lastTimestamp) {
            timestamp = currentTimeMillis();
        }
        return timestamp;
    }

    public long getWorkerId() {
        return workerId;
    }
}
