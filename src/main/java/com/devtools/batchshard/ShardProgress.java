package com.devtools.batchshard;

import java.time.Instant;

public record ShardProgress(
        int shardIndex,
        ShardStatus status,
        int processedCount,
        int totalCount,
        String errorMessage,
        Instant startedAt,
        Instant completedAt
) {
    public static ShardProgress pending(int shardIndex, int totalCount) {
        return new ShardProgress(shardIndex, ShardStatus.PENDING, 0, totalCount, null, null, null);
    }

    public static ShardProgress running(int shardIndex, int processedCount, int totalCount, Instant startedAt) {
        return new ShardProgress(shardIndex, ShardStatus.RUNNING, processedCount, totalCount, null, startedAt, null);
    }

    public static ShardProgress success(int shardIndex, int processedCount, int totalCount, Instant startedAt, Instant completedAt) {
        return new ShardProgress(shardIndex, ShardStatus.SUCCESS, processedCount, totalCount, null, startedAt, completedAt);
    }

    public static ShardProgress failed(int shardIndex, int processedCount, int totalCount, String errorMessage, Instant startedAt, Instant completedAt) {
        return new ShardProgress(shardIndex, ShardStatus.FAILED, processedCount, totalCount, errorMessage, startedAt, completedAt);
    }

    public static ShardProgress cancelled(int shardIndex, int processedCount, int totalCount, Instant startedAt, Instant completedAt) {
        return new ShardProgress(shardIndex, ShardStatus.CANCELLED, processedCount, totalCount, "Job cancelled", startedAt, completedAt);
    }

    public static ShardProgress timeout(int shardIndex, int processedCount, int totalCount, Instant startedAt, Instant completedAt) {
        return new ShardProgress(shardIndex, ShardStatus.TIMEOUT, processedCount, totalCount, "Shard timeout", startedAt, completedAt);
    }
}
