package com.devtools.tpqsatpreset;

public enum ThreadPoolPreset {
    BATCH_PROCESSING(2, 4, 100, RejectionStrategy.ABORT, 60_000L),
    ASYNC_GATEWAY(4, 8, 500, RejectionStrategy.CALLER_RUNS, 30_000L),
    EVENT_BACKFILL(8, 16, 1000, RejectionStrategy.DISCARD_OLDEST, 120_000L);

    private final int corePoolSize;
    private final int maxPoolSize;
    private final int queueCapacity;
    private final RejectionStrategy rejectionStrategy;
    private final long keepAliveMs;

    ThreadPoolPreset(int corePoolSize, int maxPoolSize, int queueCapacity,
                      RejectionStrategy rejectionStrategy, long keepAliveMs) {
        this.corePoolSize = corePoolSize;
        this.maxPoolSize = maxPoolSize;
        this.queueCapacity = queueCapacity;
        this.rejectionStrategy = rejectionStrategy;
        this.keepAliveMs = keepAliveMs;
    }

    public int getCorePoolSize() {
        return corePoolSize;
    }

    public int getMaxPoolSize() {
        return maxPoolSize;
    }

    public int getQueueCapacity() {
        return queueCapacity;
    }

    public RejectionStrategy getRejectionStrategy() {
        return rejectionStrategy;
    }

    public long getKeepAliveMs() {
        return keepAliveMs;
    }
}
