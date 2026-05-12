package com.devtools.rediscache;

public record RedisCacheConfiguration(
        String keyPrefix,
        int defaultTtlSeconds,
        int maxKeyLength,
        int maxValueSize,
        int maxBatchSize,
        int connectionTimeoutMs,
        int operationTimeoutMs,
        int maxPoolSize
) {

    public static final String DEFAULT_KEY_PREFIX = "devtools:cache:";
    public static final int DEFAULT_TTL_SECONDS = 300;
    public static final int DEFAULT_MAX_KEY_LENGTH = 512;
    public static final int DEFAULT_MAX_VALUE_SIZE = 1024 * 1024;
    public static final int DEFAULT_MAX_BATCH_SIZE = 100;
    public static final int DEFAULT_CONNECTION_TIMEOUT_MS = 5000;
    public static final int DEFAULT_OPERATION_TIMEOUT_MS = 3000;
    public static final int DEFAULT_MAX_POOL_SIZE = 16;

    public static RedisCacheConfiguration defaultConfiguration() {
        return new RedisCacheConfiguration(
                DEFAULT_KEY_PREFIX,
                DEFAULT_TTL_SECONDS,
                DEFAULT_MAX_KEY_LENGTH,
                DEFAULT_MAX_VALUE_SIZE,
                DEFAULT_MAX_BATCH_SIZE,
                DEFAULT_CONNECTION_TIMEOUT_MS,
                DEFAULT_OPERATION_TIMEOUT_MS,
                DEFAULT_MAX_POOL_SIZE
        );
    }

    public RedisCacheConfiguration withKeyPrefix(String keyPrefix) {
        return new RedisCacheConfiguration(
                keyPrefix, defaultTtlSeconds, maxKeyLength, maxValueSize,
                maxBatchSize, connectionTimeoutMs, operationTimeoutMs, maxPoolSize
        );
    }

    public RedisCacheConfiguration withDefaultTtlSeconds(int defaultTtlSeconds) {
        return new RedisCacheConfiguration(
                keyPrefix, defaultTtlSeconds, maxKeyLength, maxValueSize,
                maxBatchSize, connectionTimeoutMs, operationTimeoutMs, maxPoolSize
        );
    }
}
