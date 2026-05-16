package com.devtools.logringbuffer;

import java.util.concurrent.TimeUnit;

public record LogRingBufferConfig(
        int capacity,
        int maxMessageBytes,
        int snapshotMaxEntries,
        long snapshotTimeBudgetMs,
        long blockingWriteTimeoutMs,
        int fingerprintBucketCount,
        int timeBucketCount,
        long timeBucketDurationMs,
        OverflowStrategy overflowStrategy,
        double debugSamplingRate,
        double infoSamplingRate,
        double warnSamplingRate,
        double errorSamplingRate,
        double fatalSamplingRate,
        String fingerprintSalt,
        FingerprintHashFunction hashFunction,
        DownstreamBackpressureCallback backpressureCallback
) {
    public static final int DEFAULT_CAPACITY = 1024;
    public static final int DEFAULT_MAX_MESSAGE_BYTES = 64 * 1024;
    public static final int DEFAULT_SNAPSHOT_MAX_ENTRIES = 256;
    public static final long DEFAULT_SNAPSHOT_TIME_BUDGET_MS = TimeUnit.MILLISECONDS.toMillis(100);
    public static final long DEFAULT_BLOCKING_WRITE_TIMEOUT_MS = TimeUnit.SECONDS.toMillis(5);
    public static final int DEFAULT_FINGERPRINT_BUCKET_COUNT = 64;
    public static final int DEFAULT_TIME_BUCKET_COUNT = 16;
    public static final long DEFAULT_TIME_BUCKET_DURATION_MS = TimeUnit.SECONDS.toMillis(10);
    public static final OverflowStrategy DEFAULT_OVERFLOW_STRATEGY = OverflowStrategy.DROP_OLDEST;
    public static final double DEFAULT_DEBUG_SAMPLING_RATE = 0.01;
    public static final double DEFAULT_INFO_SAMPLING_RATE = 0.1;
    public static final double DEFAULT_WARN_SAMPLING_RATE = 0.5;
    public static final double DEFAULT_ERROR_SAMPLING_RATE = 1.0;
    public static final double DEFAULT_FATAL_SAMPLING_RATE = 1.0;
    public static final String DEFAULT_FINGERPRINT_SALT = "log-ring-buffer-salt-2026-v1";

    public LogRingBufferConfig {
        if (capacity <= 0) {
            throw new LogRingBufferException("INVALID_CONFIG", "capacity must be positive");
        }
        if (maxMessageBytes <= 0) {
            throw new LogRingBufferException("INVALID_CONFIG", "maxMessageBytes must be positive");
        }
        if (snapshotMaxEntries <= 0) {
            throw new LogRingBufferException("INVALID_CONFIG", "snapshotMaxEntries must be positive");
        }
        if (snapshotTimeBudgetMs <= 0) {
            throw new LogRingBufferException("INVALID_CONFIG", "snapshotTimeBudgetMs must be positive");
        }
        if (blockingWriteTimeoutMs <= 0) {
            throw new LogRingBufferException("INVALID_CONFIG", "blockingWriteTimeoutMs must be positive");
        }
        if (fingerprintBucketCount <= 0) {
            throw new LogRingBufferException("INVALID_CONFIG", "fingerprintBucketCount must be positive");
        }
        if (timeBucketCount <= 0) {
            throw new LogRingBufferException("INVALID_CONFIG", "timeBucketCount must be positive");
        }
        if (timeBucketDurationMs <= 0) {
            throw new LogRingBufferException("INVALID_CONFIG", "timeBucketDurationMs must be positive");
        }
        if (overflowStrategy == null) {
            throw new LogRingBufferException("INVALID_CONFIG", "overflowStrategy cannot be null");
        }
        if (debugSamplingRate < 0.0 || debugSamplingRate > 1.0) {
            throw new LogRingBufferException("INVALID_CONFIG", "debugSamplingRate must be in [0.0, 1.0]");
        }
        if (infoSamplingRate < 0.0 || infoSamplingRate > 1.0) {
            throw new LogRingBufferException("INVALID_CONFIG", "infoSamplingRate must be in [0.0, 1.0]");
        }
        if (warnSamplingRate < 0.0 || warnSamplingRate > 1.0) {
            throw new LogRingBufferException("INVALID_CONFIG", "warnSamplingRate must be in [0.0, 1.0]");
        }
        if (errorSamplingRate < 0.0 || errorSamplingRate > 1.0) {
            throw new LogRingBufferException("INVALID_CONFIG", "errorSamplingRate must be in [0.0, 1.0]");
        }
        if (fatalSamplingRate < 0.0 || fatalSamplingRate > 1.0) {
            throw new LogRingBufferException("INVALID_CONFIG", "fatalSamplingRate must be in [0.0, 1.0]");
        }
        if (fingerprintSalt == null || fingerprintSalt.isEmpty()) {
            throw new LogRingBufferException("INVALID_CONFIG", "fingerprintSalt cannot be null or empty");
        }
        if (hashFunction == null) {
            throw new LogRingBufferException("INVALID_CONFIG", "hashFunction cannot be null");
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public double samplingRateFor(LogLevel level) {
        return switch (level) {
            case DEBUG -> debugSamplingRate;
            case INFO -> infoSamplingRate;
            case WARN -> warnSamplingRate;
            case ERROR -> errorSamplingRate;
            case FATAL -> fatalSamplingRate;
        };
    }

    public static class Builder {
        private int capacity = DEFAULT_CAPACITY;
        private int maxMessageBytes = DEFAULT_MAX_MESSAGE_BYTES;
        private int snapshotMaxEntries = DEFAULT_SNAPSHOT_MAX_ENTRIES;
        private long snapshotTimeBudgetMs = DEFAULT_SNAPSHOT_TIME_BUDGET_MS;
        private long blockingWriteTimeoutMs = DEFAULT_BLOCKING_WRITE_TIMEOUT_MS;
        private int fingerprintBucketCount = DEFAULT_FINGERPRINT_BUCKET_COUNT;
        private int timeBucketCount = DEFAULT_TIME_BUCKET_COUNT;
        private long timeBucketDurationMs = DEFAULT_TIME_BUCKET_DURATION_MS;
        private OverflowStrategy overflowStrategy = DEFAULT_OVERFLOW_STRATEGY;
        private double debugSamplingRate = DEFAULT_DEBUG_SAMPLING_RATE;
        private double infoSamplingRate = DEFAULT_INFO_SAMPLING_RATE;
        private double warnSamplingRate = DEFAULT_WARN_SAMPLING_RATE;
        private double errorSamplingRate = DEFAULT_ERROR_SAMPLING_RATE;
        private double fatalSamplingRate = DEFAULT_FATAL_SAMPLING_RATE;
        private String fingerprintSalt = DEFAULT_FINGERPRINT_SALT;
        private FingerprintHashFunction hashFunction = new FingerprintHashFunction.DefaultFingerprintHashFunction();
        private DownstreamBackpressureCallback backpressureCallback = (entries, used) -> false;

        public Builder capacity(int value) {
            this.capacity = value;
            return this;
        }

        public Builder maxMessageBytes(int value) {
            this.maxMessageBytes = value;
            return this;
        }

        public Builder snapshotMaxEntries(int value) {
            this.snapshotMaxEntries = value;
            return this;
        }

        public Builder snapshotTimeBudgetMs(long value) {
            this.snapshotTimeBudgetMs = value;
            return this;
        }

        public Builder blockingWriteTimeoutMs(long value) {
            this.blockingWriteTimeoutMs = value;
            return this;
        }

        public Builder fingerprintBucketCount(int value) {
            this.fingerprintBucketCount = value;
            return this;
        }

        public Builder timeBucketCount(int value) {
            this.timeBucketCount = value;
            return this;
        }

        public Builder timeBucketDurationMs(long value) {
            this.timeBucketDurationMs = value;
            return this;
        }

        public Builder overflowStrategy(OverflowStrategy value) {
            this.overflowStrategy = value;
            return this;
        }

        public Builder debugSamplingRate(double value) {
            this.debugSamplingRate = value;
            return this;
        }

        public Builder infoSamplingRate(double value) {
            this.infoSamplingRate = value;
            return this;
        }

        public Builder warnSamplingRate(double value) {
            this.warnSamplingRate = value;
            return this;
        }

        public Builder errorSamplingRate(double value) {
            this.errorSamplingRate = value;
            return this;
        }

        public Builder fatalSamplingRate(double value) {
            this.fatalSamplingRate = value;
            return this;
        }

        public Builder fingerprintSalt(String value) {
            this.fingerprintSalt = value;
            return this;
        }

        public Builder hashFunction(FingerprintHashFunction value) {
            this.hashFunction = value;
            return this;
        }

        public Builder backpressureCallback(DownstreamBackpressureCallback value) {
            this.backpressureCallback = value;
            return this;
        }

        public LogRingBufferConfig build() {
            return new LogRingBufferConfig(
                    capacity,
                    maxMessageBytes,
                    snapshotMaxEntries,
                    snapshotTimeBudgetMs,
                    blockingWriteTimeoutMs,
                    fingerprintBucketCount,
                    timeBucketCount,
                    timeBucketDurationMs,
                    overflowStrategy,
                    debugSamplingRate,
                    infoSamplingRate,
                    warnSamplingRate,
                    errorSamplingRate,
                    fatalSamplingRate,
                    fingerprintSalt,
                    hashFunction,
                    backpressureCallback
            );
        }
    }
}
