package com.devtools.batchshard;

import java.time.Instant;
import java.util.List;

public record JobProgress(
        String jobId,
        JobStatus status,
        int totalShards,
        int completedShards,
        int failedShards,
        int cancelledShards,
        int totalElements,
        int processedElements,
        List<ShardProgress> shardProgresses,
        Instant startedAt,
        Instant completedAt,
        String finalErrorMessage
) {
    public static JobProgress initial(String jobId, int totalShards, int totalElements, List<ShardProgress> shardProgresses, Instant startedAt) {
        return new JobProgress(
                jobId,
                JobStatus.ACCEPTED,
                totalShards,
                0,
                0,
                0,
                totalElements,
                0,
                shardProgresses,
                startedAt,
                null,
                null
        );
    }
}
