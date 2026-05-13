package com.devtools.batchshard;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

public record BatchShardConfig(
        int maxParallelism,
        int maxShardCount,
        int maxTotalElements,
        int maxElementPayloadBytes,
        long shardTimeoutMs,
        long jobTimeoutMs,
        ExecutorService executor,
        String shardSalt
) {
    public static final int DEFAULT_MAX_PARALLELISM = 16;
    public static final int DEFAULT_MAX_SHARD_COUNT = 1024;
    public static final int DEFAULT_MAX_TOTAL_ELEMENTS = 100000;
    public static final int DEFAULT_MAX_ELEMENT_PAYLOAD_BYTES = 64 * 1024;
    public static final long DEFAULT_SHARD_TIMEOUT_MS = TimeUnit.MINUTES.toMillis(5);
    public static final long DEFAULT_JOB_TIMEOUT_MS = TimeUnit.HOURS.toMillis(24);
    public static final String DEFAULT_SALT = "batch-shard-default-salt-2026";

    public BatchShardConfig {
        if (maxParallelism <= 0) {
            throw new BatchShardException("INVALID_CONFIG", "maxParallelism must be positive");
        }
        if (maxShardCount <= 0) {
            throw new BatchShardException("INVALID_CONFIG", "maxShardCount must be positive");
        }
        if (maxTotalElements <= 0) {
            throw new BatchShardException("INVALID_CONFIG", "maxTotalElements must be positive");
        }
        if (maxElementPayloadBytes <= 0) {
            throw new BatchShardException("INVALID_CONFIG", "maxElementPayloadBytes must be positive");
        }
        if (shardTimeoutMs <= 0) {
            throw new BatchShardException("INVALID_CONFIG", "shardTimeoutMs must be positive");
        }
        if (jobTimeoutMs <= 0) {
            throw new BatchShardException("INVALID_CONFIG", "jobTimeoutMs must be positive");
        }
        if (shardTimeoutMs > jobTimeoutMs) {
            throw new BatchShardException("INVALID_CONFIG", "shardTimeoutMs must not exceed jobTimeoutMs");
        }
        if (executor == null) {
            throw new BatchShardException("INVALID_CONFIG", "executor must not be null");
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private int maxParallelism = DEFAULT_MAX_PARALLELISM;
        private int maxShardCount = DEFAULT_MAX_SHARD_COUNT;
        private int maxTotalElements = DEFAULT_MAX_TOTAL_ELEMENTS;
        private int maxElementPayloadBytes = DEFAULT_MAX_ELEMENT_PAYLOAD_BYTES;
        private long shardTimeoutMs = DEFAULT_SHARD_TIMEOUT_MS;
        private long jobTimeoutMs = DEFAULT_JOB_TIMEOUT_MS;
        private ExecutorService executor;
        private String shardSalt = DEFAULT_SALT;

        public Builder maxParallelism(int value) {
            this.maxParallelism = value;
            return this;
        }

        public Builder maxShardCount(int value) {
            this.maxShardCount = value;
            return this;
        }

        public Builder maxTotalElements(int value) {
            this.maxTotalElements = value;
            return this;
        }

        public Builder maxElementPayloadBytes(int value) {
            this.maxElementPayloadBytes = value;
            return this;
        }

        public Builder shardTimeoutMs(long value) {
            this.shardTimeoutMs = value;
            return this;
        }

        public Builder jobTimeoutMs(long value) {
            this.jobTimeoutMs = value;
            return this;
        }

        public Builder executor(ExecutorService value) {
            this.executor = value;
            return this;
        }

        public Builder shardSalt(String value) {
            this.shardSalt = value;
            return this;
        }

        public BatchShardConfig build() {
            if (executor == null) {
                executor = java.util.concurrent.Executors.newFixedThreadPool(maxParallelism);
            }
            return new BatchShardConfig(
                    maxParallelism,
                    maxShardCount,
                    maxTotalElements,
                    maxElementPayloadBytes,
                    shardTimeoutMs,
                    jobTimeoutMs,
                    executor,
                    shardSalt
            );
        }
    }
}
