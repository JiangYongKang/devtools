package com.devtools.batchshard.api;

import com.devtools.batchshard.*;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Service
public class BatchShardService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_PARALLELISM_ILLEGAL = "PARALLELISM_ILLEGAL";
    private static final String ERROR_CODE_SHARD_OVERFLOW = "SHARD_OVERFLOW";
    private static final String ERROR_CODE_TOTAL_ELEMENTS_EXCEEDED = "TOTAL_ELEMENTS_EXCEEDED";
    private static final String ERROR_CODE_JOB_NOT_FOUND = "JOB_NOT_FOUND";

    private final BatchShardConfig config;
    private final BatchShardScheduler<Object> scheduler;
    private final Map<String, JobProgress> jobResults;

    public BatchShardService() {
        this.config = BatchShardConfig.builder()
                .executor(Executors.newFixedThreadPool(4))
                .shardTimeoutMs(30000)
                .jobTimeoutMs(60000)
                .build();
        this.scheduler = new BatchShardScheduler<>(config);
        this.jobResults = new ConcurrentHashMap<>();
    }

    public BatchShardService(BatchShardConfig config) {
        this.config = config;
        this.scheduler = new BatchShardScheduler<>(config);
        this.jobResults = new ConcurrentHashMap<>();
    }

    public JobProgress submitAndWait(List<BatchShardElement<Object>> elements, int parallelism, int shardCount,
                                     ShardWorker<Object> worker) {
        validateRequest(elements, parallelism, shardCount);

        String jobId = scheduler.submit(elements, parallelism, shardCount, worker, p -> {});

        JobProgress progress = scheduler.getProgress(jobId);
        jobResults.put(jobId, progress);
        return progress;
    }

    public JobProgress getJobProgress(String jobId) {
        if (jobId == null || jobId.isEmpty()) {
            throw new BatchShardException(ERROR_CODE_NULL_INPUT, "jobId cannot be null or empty");
        }
        JobProgress progress = jobResults.get(jobId);
        if (progress == null) {
            throw new BatchShardException(ERROR_CODE_JOB_NOT_FOUND, "Job not found: " + jobId);
        }
        return progress;
    }

    private void validateRequest(List<BatchShardElement<Object>> elements, int parallelism, int shardCount) {
        if (elements == null) {
            throw new BatchShardException(ERROR_CODE_NULL_INPUT, "elements cannot be null");
        }

        if (parallelism <= 0 || parallelism > config.maxParallelism()) {
            throw new BatchShardException(ERROR_CODE_PARALLELISM_ILLEGAL,
                    "Parallelism must be between 1 and " + config.maxParallelism() + ", requested: " + parallelism,
                    config.maxParallelism());
        }

        if (shardCount <= 0 || shardCount > config.maxShardCount()) {
            throw new BatchShardException(ERROR_CODE_SHARD_OVERFLOW,
                    "Shard count must be between 1 and " + config.maxShardCount() + ", requested: " + shardCount,
                    config.maxShardCount());
        }

        if (elements.size() > config.maxTotalElements()) {
            throw new BatchShardException(ERROR_CODE_TOTAL_ELEMENTS_EXCEEDED,
                    "Total elements exceeds maximum of " + config.maxTotalElements() + ", requested: " + elements.size(),
                    config.maxTotalElements());
        }
    }

    public static int getMaxParallelism() {
        return BatchShardConfig.DEFAULT_MAX_PARALLELISM;
    }

    public static int getMaxShardCount() {
        return BatchShardConfig.DEFAULT_MAX_SHARD_COUNT;
    }

    public static int getMaxTotalElements() {
        return BatchShardConfig.DEFAULT_MAX_TOTAL_ELEMENTS;
    }

    public static int getMaxElementPayloadBytes() {
        return BatchShardConfig.DEFAULT_MAX_ELEMENT_PAYLOAD_BYTES;
    }
}
