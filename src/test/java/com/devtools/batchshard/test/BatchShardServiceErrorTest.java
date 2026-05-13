package com.devtools.batchshard.test;

import com.devtools.batchshard.*;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class BatchShardServiceErrorTest {

    @Test
    void testSingleShardFailure() {
        BatchShardConfig config = BatchShardConfig.builder()
                .executor(new SynchronousExecutorService())
                .maxParallelism(4)
                .maxShardCount(4)
                .maxTotalElements(100)
                .shardTimeoutMs(2000)
                .jobTimeoutMs(5000)
                .build();

        BatchShardScheduler<Object> scheduler = new BatchShardScheduler<>(config);

        List<BatchShardElement<Object>> elements = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            elements.add(BatchShardElement.of("user_" + i, "payload_" + i));
        }

        final AtomicReference<JobProgress> finalProgress = new AtomicReference<>();
        final AtomicInteger callCount = new AtomicInteger(0);

        String jobId = scheduler.submit(elements, 2, 4, (items, callback) -> {
            int processed = 0;
            for (BatchShardElement<Object> element : items) {
                processed++;
                if ("user_5".equals(element.shardKey()) || "user_10".equals(element.shardKey())) {
                    throw new RuntimeException("Simulated failure at key: " + element.shardKey());
                }
                callback.onProgress(processed);
            }
        }, progress -> {
            callCount.incrementAndGet();
            finalProgress.set(progress);
        });

        JobProgress progress = scheduler.getProgress(jobId);

        assertTrue(progress.status() == JobStatus.PARTIAL_SUCCESS || progress.status() == JobStatus.FAILED);
        assertEquals(4, progress.totalShards());
        assertTrue(progress.failedShards() > 0);

        boolean hasFailedShard = false;
        for (ShardProgress sp : progress.shardProgresses()) {
            if (sp.status() == ShardStatus.FAILED) {
                hasFailedShard = true;
                assertNotNull(sp.errorMessage());
            }
        }
        assertTrue(hasFailedShard);
    }

    @Test
    void testJobCancellation() {
        BatchShardConfig config = BatchShardConfig.builder()
                .executor(new SynchronousExecutorService())
                .maxParallelism(4)
                .maxShardCount(4)
                .maxTotalElements(100)
                .shardTimeoutMs(2000)
                .jobTimeoutMs(5000)
                .build();

        BatchShardScheduler<Object> scheduler = new BatchShardScheduler<>(config);

        List<BatchShardElement<Object>> elements = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            elements.add(BatchShardElement.of("item_" + i, "data_" + i));
        }

        final AtomicReference<String> jobIdRef = new AtomicReference<>();
        final AtomicBoolean shouldCancel = new AtomicBoolean(true);

        String jobId = scheduler.submit(elements, 2, 4, (items, callback) -> {
            int processed = 0;
            for (BatchShardElement<Object> element : items) {
                if (shouldCancel.get() && jobIdRef.get() != null) {
                    try {
                        scheduler.cancel(jobIdRef.get());
                    } catch (BatchShardException e) {
                    }
                }
                processed++;
                callback.onProgress(processed);
            }
        }, p -> {});

        jobIdRef.set(jobId);

        JobProgress progress = scheduler.getProgress(jobId);
        assertEquals(4, progress.totalShards());
    }

    @Test
    void testNullInputThrows() {
        BatchShardConfig config = BatchShardConfig.builder()
                .executor(new SynchronousExecutorService())
                .maxParallelism(4)
                .maxShardCount(8)
                .maxTotalElements(100)
                .shardTimeoutMs(2000)
                .jobTimeoutMs(5000)
                .build();

        BatchShardScheduler<Object> scheduler = new BatchShardScheduler<>(config);

        BatchShardException e = assertThrows(BatchShardException.class, () -> {
            scheduler.submit(null, 2, 4, (items, cb) -> {}, p -> {});
        });
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testGetProgressForNonExistentJobThrows() {
        BatchShardConfig config = BatchShardConfig.builder()
                .executor(new SynchronousExecutorService())
                .maxParallelism(4)
                .maxShardCount(8)
                .maxTotalElements(100)
                .shardTimeoutMs(2000)
                .jobTimeoutMs(5000)
                .build();

        BatchShardScheduler<Object> scheduler = new BatchShardScheduler<>(config);

        BatchShardException e = assertThrows(BatchShardException.class, () -> {
            scheduler.getProgress("non-existent-job-id");
        });
        assertEquals("JOB_NOT_FOUND", e.getErrorCode());
    }

    @Test
    void testElementPayloadTooLarge() {
        BatchShardConfig config = BatchShardConfig.builder()
                .executor(new SynchronousExecutorService())
                .maxParallelism(4)
                .maxShardCount(8)
                .maxTotalElements(100)
                .maxElementPayloadBytes(100)
                .shardTimeoutMs(2000)
                .jobTimeoutMs(5000)
                .build();

        BatchShardScheduler<Object> scheduler = new BatchShardScheduler<>(config);

        StringBuilder largePayload = new StringBuilder();
        for (int i = 0; i < 200; i++) {
            largePayload.append("x");
        }

        List<BatchShardElement<Object>> elements = List.of(
                BatchShardElement.of("key1", "small"),
                BatchShardElement.of("key2", largePayload.toString())
        );

        BatchShardException e = assertThrows(BatchShardException.class, () -> {
            scheduler.submit(elements, 2, 4, (items, cb) -> {}, p -> {});
        });
        assertEquals("ELEMENT_PAYLOAD_TOO_LARGE", e.getErrorCode());
        assertEquals(100, e.getMaxAllowed());
    }
}
