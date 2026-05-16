package com.devtools.imagebatch.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import com.devtools.imagebatch.BudgetConfig;
import com.devtools.imagebatch.BudgetManager;
import com.devtools.imagebatch.ImageBatchException;
import com.devtools.imagebatch.ImageBatchOrchestrator;
import com.devtools.imagebatch.ImageInput;
import com.devtools.imagebatch.ImageProcessor;
import com.devtools.imagebatch.InMemoryImageProcessor;
import com.devtools.imagebatch.ItemProgress;
import com.devtools.imagebatch.ItemStatus;
import com.devtools.imagebatch.JobProgress;
import com.devtools.imagebatch.JobStatus;
import com.devtools.imagebatch.PolicyValidator;
import com.devtools.imagebatch.ProcessingPolicy;

/**
 * 编排器测试：部分失败、取消竞争分支。
 * 
 * 使用内存图像替身，不依赖真实文件系统。
 */
class ImageBatchOrchestratorBoundaryTest {

    @Test
    void testPartialFailureAggregation_ConsistentCounts() throws Exception {
        InMemoryImageProcessor failingProcessor = new InMemoryImageProcessor(true, 2);

        BudgetConfig config = new BudgetConfig(
                100, 100_000_000L, 1_000_000_000L,
                524_288, 3, 60_000L, 300_000L
        );

        ImageBatchOrchestrator orchestrator = new ImageBatchOrchestrator(
                new PolicyValidator(config),
                new BudgetManager(config),
                failingProcessor,
                config,
                Executors.newSingleThreadExecutor()
        );

        List<ImageInput> inputs = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            inputs.add(new ImageInput(
                    String.valueOf(i),
                    "s3://img-" + i + ".jpg",
                    "digest-" + i,
                    800, 600,
                    "image/jpeg",
                    null
            ));
        }

        String jobId = orchestrator.submit(inputs, ProcessingPolicy.defaultPolicy(), null);

        TimeUnit.MILLISECONDS.sleep(200);

        JobProgress progress = orchestrator.getProgress(jobId);

        assertTrue(progress.isConsistent(), "Progress counts must be consistent");
        assertEquals(5, progress.totalItems());
        assertEquals(5, progress.queuedItems() + progress.processingItems()
                + progress.succeededItems() + progress.failedItems()
                + progress.skippedItems() + progress.cancelledItems());
    }

    @Test
    void testCancelQueuedJob_SkipsUnprocessed() throws Exception {
        BudgetConfig config = new BudgetConfig(
                100, 100_000_000L, 1_000_000_000L,
                524_288, 3, 60_000L, 300_000L
        );

        ImageBatchOrchestrator orchestrator = new ImageBatchOrchestrator(
                new PolicyValidator(config),
                new BudgetManager(config),
                new InMemoryImageProcessor(),
                config,
                Executors.newSingleThreadExecutor()
        );

        List<ImageInput> inputs = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            inputs.add(new ImageInput(
                    String.valueOf(i),
                    "s3://img-" + i + ".jpg",
                    "digest-" + i,
                    800, 600,
                    "image/jpeg",
                    null
            ));
        }

        String jobId = orchestrator.submit(inputs, ProcessingPolicy.defaultPolicy(), null);

        boolean cancelled = orchestrator.cancel(jobId);
        assertTrue(cancelled);

        TimeUnit.MILLISECONDS.sleep(300);

        JobProgress progress = orchestrator.getProgress(jobId);
        JobStatus status = progress.status();

        assertTrue(status == JobStatus.CANCELLED || status == JobStatus.SUCCEEDED
                || status == JobStatus.PARTIAL_FAILED);

        assertTrue(progress.isConsistent());
        assertEquals(10, progress.totalItems());
    }

    @Test
    void testCancelTerminalJob_ThrowsException() throws Exception {
        BudgetConfig config = new BudgetConfig(
                10, 100_000_000L, 1_000_000_000L,
                524_288, 3, 60_000L, 300_000L
        );

        ImageBatchOrchestrator orchestrator = new ImageBatchOrchestrator(
                new PolicyValidator(config),
                new BudgetManager(config),
                new InMemoryImageProcessor(),
                config,
                Executors.newSingleThreadExecutor()
        );

        List<ImageInput> inputs = List.of(
                new ImageInput("0", "s3://a.jpg", "d-a", 100, 100, "image/jpeg", null)
        );

        String jobId = orchestrator.submit(inputs, ProcessingPolicy.defaultPolicy(), null);

        TimeUnit.MILLISECONDS.sleep(200);

        JobProgress progress = orchestrator.getProgress(jobId);
        assertTrue(progress.status().isTerminal());

        ImageBatchException ex = assertThrows(ImageBatchException.class,
                () -> orchestrator.cancel(jobId));
        assertEquals("JOB_ALREADY_TERMINAL", ex.getErrorCode());
    }

    @Test
    void testOutputDeterminism_SameInputSameSeed() {
        InMemoryImageProcessor processor = new InMemoryImageProcessor();
        ProcessingPolicy policy1 = new ProcessingPolicy(
                "1.0.0",
                12345L,
                ProcessingPolicy.defaultPolicy().resizePolicy(),
                null,
                ProcessingPolicy.defaultPolicy().outputFormat(),
                ProcessingPolicy.defaultPolicy().metadataLevel(),
                ProcessingPolicy.defaultPolicy().targetColorSpace(),
                false,
                85,
                6
        );
        ProcessingPolicy policy2 = new ProcessingPolicy(
                "1.0.0",
                12345L,
                ProcessingPolicy.defaultPolicy().resizePolicy(),
                null,
                ProcessingPolicy.defaultPolicy().outputFormat(),
                ProcessingPolicy.defaultPolicy().metadataLevel(),
                ProcessingPolicy.defaultPolicy().targetColorSpace(),
                false,
                85,
                6
        );

        ImageInput input = new ImageInput("0", "s3://a.jpg", "test-digest", 100, 100, "image/jpeg", null);

        ImageProcessor.ProcessResult r1 = processor.process(input, policy1, null);
        ImageProcessor.ProcessResult r2 = processor.process(input, policy2, null);

        assertTrue(r1.success());
        assertTrue(r2.success());
        assertEquals(r1.outputDigest(), r2.outputDigest());
    }

    @Test
    void testOutputDeterminism_DifferentSeedDifferentResult() {
        InMemoryImageProcessor processor = new InMemoryImageProcessor();
        ProcessingPolicy policy1 = new ProcessingPolicy(
                "1.0.0",
                11111L,
                ProcessingPolicy.defaultPolicy().resizePolicy(),
                null,
                ProcessingPolicy.defaultPolicy().outputFormat(),
                ProcessingPolicy.defaultPolicy().metadataLevel(),
                ProcessingPolicy.defaultPolicy().targetColorSpace(),
                false,
                85,
                6
        );
        ProcessingPolicy policy2 = new ProcessingPolicy(
                "1.0.0",
                22222L,
                ProcessingPolicy.defaultPolicy().resizePolicy(),
                null,
                ProcessingPolicy.defaultPolicy().outputFormat(),
                ProcessingPolicy.defaultPolicy().metadataLevel(),
                ProcessingPolicy.defaultPolicy().targetColorSpace(),
                false,
                85,
                6
        );

        ImageInput input = new ImageInput("0", "s3://a.jpg", "test-digest", 100, 100, "image/jpeg", null);

        ImageProcessor.ProcessResult r1 = processor.process(input, policy1, null);
        ImageProcessor.ProcessResult r2 = processor.process(input, policy2, null);

        assertNotEquals(r1.outputDigest(), r2.outputDigest());
    }

    @Test
    void testGetProgress_NonExistentJob() {
        ImageBatchOrchestrator orchestrator = new ImageBatchOrchestrator();

        ImageBatchException ex = assertThrows(ImageBatchException.class,
                () -> orchestrator.getProgress("non-existent-job"));
        assertEquals("JOB_NOT_FOUND", ex.getErrorCode());
    }

    @Test
    void testProgressAggregation_AllSuccess() throws Exception {
        BudgetConfig config = new BudgetConfig(
                10, 100_000_000L, 1_000_000_000L,
                524_288, 3, 60_000L, 300_000L
        );

        ImageBatchOrchestrator orchestrator = new ImageBatchOrchestrator(
                new PolicyValidator(config),
                new BudgetManager(config),
                new InMemoryImageProcessor(),
                config,
                Executors.newSingleThreadExecutor()
        );

        List<ImageInput> inputs = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            inputs.add(new ImageInput(
                    String.valueOf(i), "s3://" + i + ".jpg", "d-" + i,
                    100, 100, "image/jpeg", null
            ));
        }

        String jobId = orchestrator.submit(inputs, ProcessingPolicy.defaultPolicy(), null);

        TimeUnit.MILLISECONDS.sleep(300);

        JobProgress progress = orchestrator.getProgress(jobId);

        assertEquals(JobStatus.SUCCEEDED, progress.status());
        assertEquals(3, progress.totalItems());
        assertEquals(3, progress.succeededItems());
        assertEquals(0, progress.failedItems());
        assertTrue(progress.isConsistent());

        for (ItemProgress ip : progress.itemProgresses()) {
            assertEquals(ItemStatus.SUCCEEDED, ip.status());
            assertNotNull(ip.outputDigest());
        }
    }
}
