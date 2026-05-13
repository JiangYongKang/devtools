package com.devtools.batchshard.test;

import com.devtools.batchshard.*;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BatchShardServiceSuccessTest {

    @Test
    void testMultipleShardsSuccess() {
        BatchShardConfig config = BatchShardConfig.builder()
                .executor(new SynchronousExecutorService())
                .maxParallelism(4)
                .maxShardCount(8)
                .maxTotalElements(1000)
                .shardTimeoutMs(2000)
                .jobTimeoutMs(5000)
                .build();

        BatchShardScheduler<Object> scheduler = new BatchShardScheduler<>(config);

        List<BatchShardElement<Object>> elements = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            elements.add(BatchShardElement.of("user_" + i, "payload_" + i));
        }

        String jobId = scheduler.submit(elements, 2, 4, (items, callback) -> {
            int processed = 0;
            for (int i = 0; i < items.size(); i++) {
                processed++;
                callback.onProgress(processed);
            }
        }, p -> {});

        JobProgress progress = scheduler.getProgress(jobId);

        assertEquals(JobStatus.SUCCESS, progress.status());
        assertEquals(4, progress.totalShards());
        assertEquals(4, progress.completedShards());
        assertEquals(0, progress.failedShards());
        assertEquals(0, progress.cancelledShards());
        assertEquals(20, progress.totalElements());
        assertEquals(20, progress.processedElements());
        assertNotNull(progress.startedAt());
        assertNotNull(progress.completedAt());

        for (ShardProgress sp : progress.shardProgresses()) {
            assertEquals(ShardStatus.SUCCESS, sp.status());
            assertEquals(sp.totalCount(), sp.processedCount());
        }
    }

    @Test
    void testConsistentShardBoundaryWithSameSalt() {
        ShardStrategy strategy = new ConsistentHashShardStrategy();
        String salt = "test-salt-123";

        List<BatchShardElement<Object>> elements = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            elements.add(BatchShardElement.of("key_" + i, "data_" + i));
        }

        List<BatchShard<Object>> result1 = strategy.partition(elements, 8, salt);
        List<BatchShard<Object>> result2 = strategy.partition(elements, 8, salt);

        assertEquals(result1.size(), result2.size());
        for (int i = 0; i < result1.size(); i++) {
            assertEquals(result1.get(i).size(), result2.get(i).size());
            assertEquals(result1.get(i).shardIndex(), result2.get(i).shardIndex());
        }
    }

    @Test
    void testParallelismValidation() {
        BatchShardConfig config = BatchShardConfig.builder()
                .executor(new SynchronousExecutorService())
                .maxParallelism(8)
                .maxShardCount(16)
                .maxTotalElements(100)
                .shardTimeoutMs(2000)
                .jobTimeoutMs(5000)
                .build();

        BatchShardScheduler<Object> scheduler = new BatchShardScheduler<>(config);

        List<BatchShardElement<Object>> elements = List.of(
                BatchShardElement.of("k1", "v1"),
                BatchShardElement.of("k2", "v2")
        );

        BatchShardException e = assertThrows(BatchShardException.class, () -> {
            scheduler.submit(elements, 0, 4, (items, cb) -> {}, p -> {});
        });
        assertEquals("PARALLELISM_ILLEGAL", e.getErrorCode());
        assertEquals(8, e.getMaxAllowed());

        e = assertThrows(BatchShardException.class, () -> {
            scheduler.submit(elements, 9, 4, (items, cb) -> {}, p -> {});
        });
        assertEquals("PARALLELISM_ILLEGAL", e.getErrorCode());
        assertEquals(8, e.getMaxAllowed());
    }

    @Test
    void testShardCountValidation() {
        BatchShardConfig config = BatchShardConfig.builder()
                .executor(new SynchronousExecutorService())
                .maxParallelism(4)
                .maxShardCount(8)
                .maxTotalElements(100)
                .shardTimeoutMs(2000)
                .jobTimeoutMs(5000)
                .build();

        BatchShardScheduler<Object> scheduler = new BatchShardScheduler<>(config);

        List<BatchShardElement<Object>> elements = List.of(
                BatchShardElement.of("k1", "v1")
        );

        BatchShardException e = assertThrows(BatchShardException.class, () -> {
            scheduler.submit(elements, 2, 0, (items, cb) -> {}, p -> {});
        });
        assertEquals("SHARD_OVERFLOW", e.getErrorCode());
        assertEquals(8, e.getMaxAllowed());

        e = assertThrows(BatchShardException.class, () -> {
            scheduler.submit(elements, 2, 9, (items, cb) -> {}, p -> {});
        });
        assertEquals("SHARD_OVERFLOW", e.getErrorCode());
        assertEquals(8, e.getMaxAllowed());
    }

    @Test
    void testTotalElementsExceeded() {
        BatchShardConfig config = BatchShardConfig.builder()
                .executor(new SynchronousExecutorService())
                .maxParallelism(4)
                .maxShardCount(8)
                .maxTotalElements(5)
                .shardTimeoutMs(2000)
                .jobTimeoutMs(5000)
                .build();

        BatchShardScheduler<Object> scheduler = new BatchShardScheduler<>(config);

        List<BatchShardElement<Object>> elements = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            elements.add(BatchShardElement.of("k" + i, "v" + i));
        }

        BatchShardException e = assertThrows(BatchShardException.class, () -> {
            scheduler.submit(elements, 2, 4, (items, cb) -> {}, p -> {});
        });
        assertEquals("TOTAL_ELEMENTS_EXCEEDED", e.getErrorCode());
        assertEquals(5, e.getMaxAllowed());
    }
}
