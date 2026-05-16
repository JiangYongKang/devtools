package com.devtools.imagebatch;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 图片批处理编排器。
 * 
 * 契约：
 * - 批处理编排、策略校验、进度聚合同源
 * - 禁止在适配层复制第二套预算或计数语义
 * - 取消后已提交子项的终态可推演
 * 
 * 线程安全：
 * - 内部使用 ConcurrentHashMap 和原子变量
 * - 多线程提交/查询安全
 */
public class ImageBatchOrchestrator {

    private static final String ERROR_CODE_JOB_NOT_FOUND = "JOB_NOT_FOUND";
    private static final String ERROR_CODE_JOB_ALREADY_TERMINAL = "JOB_ALREADY_TERMINAL";

    private final PolicyValidator policyValidator;
    private final BudgetManager budgetManager;
    private final ImageProcessor imageProcessor;
    private final BudgetConfig budgetConfig;
    private final ExecutorService executor;
    private final ConcurrentMap<String, JobState> jobStates;

    /**
     * 默认构造函数。
     * 使用默认配置和单线程执行器（便于单测同步控制）
     * 
     * 像素与内存假设：
     * - 仅元数据存储，不持久化原图
     * - 临时句柄生命周期：任务完成后清理
     * 
     * 线程安全边界：
     * - 并发提交安全，查询安全
     * 
     * 最坏情况复杂度：O(1)
     */
    public ImageBatchOrchestrator() {
        this(new PolicyValidator(), new BudgetManager(), new InMemoryImageProcessor(),
                BudgetConfig.defaultConfig(), Executors.newSingleThreadExecutor());
    }

    /**
     * 全参数构造函数。
     * 允许注入依赖，便于单测
     * 最坏情况复杂度：O(1)
     */
    public ImageBatchOrchestrator(
            PolicyValidator policyValidator,
            BudgetManager budgetManager,
            ImageProcessor imageProcessor,
            BudgetConfig budgetConfig,
            ExecutorService executor
    ) {
        this.policyValidator = policyValidator != null ? policyValidator : new PolicyValidator();
        this.budgetManager = budgetManager != null ? budgetManager : new BudgetManager();
        this.imageProcessor = imageProcessor != null ? imageProcessor : new InMemoryImageProcessor();
        this.budgetConfig = budgetConfig != null ? budgetConfig : BudgetConfig.defaultConfig();
        this.executor = executor != null ? executor : Executors.newSingleThreadExecutor();
        this.jobStates = new ConcurrentHashMap<>();
    }

    /**
     * 提交批处理任务。
     * 
     * 校验顺序：策略 -> 预算 -> 水印素材（如有）
     * 
     * 像素与内存假设：
     * - 仅存储输入引用和摘要，不全量存储原图
     * - 预估总像素用于预算校验
     * 
     * 线程安全边界：
     * - 原子状态初始化
     * - 多线程提交安全
     * 
     * 取消协作语义：
     * - 返回后任务异步执行
     * - 可通过 cancel 方法取消
     * 
     * 最坏情况复杂度：O(N)，N 为输入列表长度
     * 
     * @param inputs 输入列表
     * @param policy 处理策略
     * @param watermarkAssetBytes 水印素材字节（可选）
     * @return 任务 ID
     * @throws ImageBatchException 校验失败时抛出
     */
    public String submit(
            List<ImageInput> inputs,
            ProcessingPolicy policy,
            byte[] watermarkAssetBytes
    ) {
        policyValidator.validatePolicy(policy);
        long totalPixels = budgetManager.validateAndEstimateTotalPixels(inputs, policy);
        if (watermarkAssetBytes != null) {
            policyValidator.validateWatermarkAsset(watermarkAssetBytes, policy);
        }

        String jobId = UUID.randomUUID().toString();
        String fingerprint = policy.computeFingerprint();

        List<ItemProgress> itemProgresses = new ArrayList<>(inputs.size());
        for (ImageInput input : inputs) {
            long itemPixels = budgetManager.estimateItemPixels(input);
            itemProgresses.add(ItemProgress.queued(
                    input.id(),
                    input.digest(),
                    itemPixels
            ));
        }

        JobState jobState = new JobState(
                jobId,
                fingerprint,
                policy,
                new ArrayList<>(inputs),
                itemProgresses,
                totalPixels,
                imageProcessor
        );

        jobStates.put(jobId, jobState);

        executor.submit(() -> executeJob(jobState));

        return jobId;
    }

    /**
     * 获取任务进度。
     * 
     * 像素与内存假设：仅聚合元数据
     * 线程安全边界：原子读取状态
     * 最坏情况复杂度：O(N)，N 为子项数
     * 
     * @param jobId 任务 ID
     * @return 任务进度
     * @throws ImageBatchException 任务不存在时抛出
     */
    public JobProgress getProgress(String jobId) {
        JobState state = jobStates.get(jobId);
        if (state == null) {
            throw new ImageBatchException(ERROR_CODE_JOB_NOT_FOUND, "Job not found: " + jobId);
        }
        return state.aggregateProgress();
    }

    /**
     * 取消任务。
     * 
     * 取消后终态推演规则（DOC 可推演）：
     * - QUEUED 子项 → SKIPPED
     * - PROCESSING 子项 → 等待当前完成或中断 → SUCCEEDED/FAILED/CANCELLED
     * 
     * 像素与内存假设：仅设置标志，不立即释放像素
     * 线程安全边界：原子状态转换
     * 最坏情况复杂度：O(1)
     * 
     * @param jobId 任务 ID
     * @return 是否成功发起取消
     * @throws ImageBatchException 任务不存在或已终态时抛出
     */
    public boolean cancel(String jobId) {
        JobState state = jobStates.get(jobId);
        if (state == null) {
            throw new ImageBatchException(ERROR_CODE_JOB_NOT_FOUND, "Job not found: " + jobId);
        }

        JobProgress current = state.aggregateProgress();
        if (current.status().isTerminal()) {
            throw new ImageBatchException(
                    ERROR_CODE_JOB_ALREADY_TERMINAL,
                    "Job already in terminal state: " + current.status(),
                    "Cannot cancel terminal job"
            );
        }

        return state.cancel();
    }

    /**
     * 执行任务。
     * 
     * 处理策略：
     * - 依次处理每个子项
     * - 定期检查取消标志
     * - 取消后未开始子项标记为 SKIPPED
     * 
     * 像素与内存假设：
     * - 单个子项处理完成后释放临时像素缓冲
     * - 不在领域层持久化原图
     * 
     * 最坏情况复杂度：O(N * P)，N 为子项数，P 为单个处理时间
     */
    private void executeJob(JobState jobState) {
        jobState.markStarted();

        for (int i = 0; i < jobState.inputs.size(); i++) {
            if (jobState.isCancelled()) {
                jobState.markRemainingSkipped(i);
                break;
            }

            ImageInput input = jobState.inputs.get(i);
            processItem(jobState, i, input);
        }

        jobState.markCompleted();
    }

    /**
     * 处理单个子项。
     * 像素与内存假设：依赖 ImageProcessor 实现
     */
    private void processItem(JobState jobState, int index, ImageInput input) {
        jobState.markItemProcessing(index);

        try {
            ImageProcessor.ProcessResult result = imageProcessor.process(
                    input,
                    jobState.policy,
                    jobState.cancelled
            );

            if (result.success()) {
                jobState.markItemSuccess(
                        index,
                        result.outputStorageRef(),
                        result.outputDigest(),
                        result.processedPixels()
                );
            } else {
                jobState.markItemFailed(index, result.errorCode(), result.errorMessage());
            }
        } catch (ImageBatchException e) {
            jobState.markItemFailed(index, e.getErrorCode(), e.getMessage());
        } catch (Exception e) {
            jobState.markItemFailed(index, "ITEM_PROCESS_ERROR", e.getMessage());
        }
    }

    /**
     * 获取策略校验器。
     * 最坏情况复杂度：O(1)
     */
    public PolicyValidator getPolicyValidator() {
        return policyValidator;
    }

    /**
     * 获取预算管理器。
     * 最坏情况复杂度：O(1)
     */
    public BudgetManager getBudgetManager() {
        return budgetManager;
    }

    /**
     * 获取预算配置。
     * 最坏情况复杂度：O(1)
     */
    public BudgetConfig getBudgetConfig() {
        return budgetConfig;
    }

    /**
     * 任务内部状态。
     * 
     * 取消协作语义：
     * - cancelled 为 true 后，新子项标记为 SKIPPED
     * - 处理中的子项检查 cancelled 标志
     * - 终态确定后不可变
     */
    private static class JobState {
        final String jobId;
        final String policyFingerprint;
        final ProcessingPolicy policy;
        final List<ImageInput> inputs;
        final List<AtomicReference<ItemProgress>> itemProgresses;
        final ImageProcessor processor;
        final AtomicReference<JobStatus> jobStatus;
        final AtomicBoolean cancelled;
        final long createdAtMs;
        final long totalPixels;
        volatile Long startedAtMs;
        volatile Long completedAtMs;

        JobState(
                String jobId,
                String policyFingerprint,
                ProcessingPolicy policy,
                List<ImageInput> inputs,
                List<ItemProgress> initialProgresses,
                long totalPixels,
                ImageProcessor processor
        ) {
            this.jobId = jobId;
            this.policyFingerprint = policyFingerprint;
            this.policy = policy;
            this.inputs = Collections.unmodifiableList(inputs);
            this.itemProgresses = new ArrayList<>(initialProgresses.size());
            for (ItemProgress p : initialProgresses) {
                this.itemProgresses.add(new AtomicReference<>(p));
            }
            this.totalPixels = totalPixels;
            this.processor = processor;
            this.jobStatus = new AtomicReference<>(JobStatus.QUEUED);
            this.cancelled = new AtomicBoolean(false);
            this.createdAtMs = System.currentTimeMillis();
        }

        boolean isCancelled() {
            return cancelled.get();
        }

        boolean cancel() {
            if (cancelled.compareAndSet(false, true)) {
                jobStatus.compareAndSet(JobStatus.QUEUED, JobStatus.CANCELLING);
                jobStatus.compareAndSet(JobStatus.IN_PROGRESS, JobStatus.CANCELLING);
                return true;
            }
            return false;
        }

        void markStarted() {
            this.startedAtMs = System.currentTimeMillis();
            jobStatus.set(JobStatus.IN_PROGRESS);
        }

        void markItemProcessing(int index) {
            AtomicReference<ItemProgress> ref = itemProgresses.get(index);
            ItemProgress current = ref.get();
            ref.set(new ItemProgress(
                    current.itemId(),
                    current.inputDigest(),
                    ItemStatus.PROCESSING,
                    current.processedPixels(),
                    current.totalPixels(),
                    null, null, null, null,
                    System.currentTimeMillis(),
                    null
            ));
        }

        void markItemSuccess(int index, String outputRef, String outputDigest, long processedPixels) {
            AtomicReference<ItemProgress> ref = itemProgresses.get(index);
            ItemProgress current = ref.get();
            ref.set(new ItemProgress(
                    current.itemId(),
                    current.inputDigest(),
                    ItemStatus.SUCCEEDED,
                    processedPixels > 0 ? processedPixels : current.totalPixels(),
                    current.totalPixels(),
                    outputRef,
                    outputDigest,
                    null, null,
                    current.startedAtMs(),
                    System.currentTimeMillis()
            ));
        }

        void markItemFailed(int index, String errorCode, String errorMessage) {
            AtomicReference<ItemProgress> ref = itemProgresses.get(index);
            ItemProgress current = ref.get();
            ref.set(new ItemProgress(
                    current.itemId(),
                    current.inputDigest(),
                    ItemStatus.FAILED,
                    current.processedPixels(),
                    current.totalPixels(),
                    null, null,
                    errorCode, errorMessage,
                    current.startedAtMs(),
                    System.currentTimeMillis()
            ));
        }

        void markRemainingSkipped(int startIndex) {
            for (int i = startIndex; i < itemProgresses.size(); i++) {
                AtomicReference<ItemProgress> ref = itemProgresses.get(i);
                ItemProgress current = ref.get();
                ref.set(new ItemProgress(
                        current.itemId(),
                        current.inputDigest(),
                        ItemStatus.SKIPPED,
                        0,
                        current.totalPixels(),
                        null, null, null, null,
                        null,
                        System.currentTimeMillis()
                ));
            }
        }

        void markCompleted() {
            this.completedAtMs = System.currentTimeMillis();

            int successCount = 0;
            int failedCount = 0;
            int skippedCount = 0;
            int cancelledCount = 0;

            for (AtomicReference<ItemProgress> ref : itemProgresses) {
                ItemStatus status = ref.get().status();
                switch (status) {
                    case SUCCEEDED -> successCount++;
                    case FAILED -> failedCount++;
                    case SKIPPED -> skippedCount++;
                    case CANCELLED -> cancelledCount++;
                    case PROCESSING, QUEUED -> skippedCount++;
                }
            }

            JobStatus finalStatus;
            if (cancelled.get()) {
                finalStatus = JobStatus.CANCELLED;
            } else if (failedCount > 0 && successCount > 0) {
                finalStatus = JobStatus.PARTIAL_FAILED;
            } else if (failedCount > 0) {
                finalStatus = JobStatus.FAILED;
            } else if (successCount == itemProgresses.size()) {
                finalStatus = JobStatus.SUCCEEDED;
            } else {
                finalStatus = JobStatus.FAILED;
            }

            jobStatus.set(finalStatus);
        }

        JobProgress aggregateProgress() {
            List<ItemProgress> progresses = new ArrayList<>(itemProgresses.size());
            int queued = 0, processing = 0, succeeded = 0, failed = 0, skipped = 0, cancelled = 0;
            long processedPixels = 0;

            for (AtomicReference<ItemProgress> ref : itemProgresses) {
                ItemProgress p = ref.get();
                progresses.add(p);

                processedPixels += p.processedPixels();

                switch (p.status()) {
                    case QUEUED -> queued++;
                    case PROCESSING -> processing++;
                    case SUCCEEDED -> succeeded++;
                    case FAILED -> failed++;
                    case SKIPPED -> skipped++;
                    case CANCELLED -> cancelled++;
                }
            }

            return new JobProgress(
                    jobId,
                    policyFingerprint,
                    jobStatus.get(),
                    itemProgresses.size(),
                    queued, processing, succeeded, failed, skipped, cancelled,
                    processedPixels,
                    totalPixels,
                    Collections.unmodifiableList(progresses),
                    createdAtMs,
                    startedAtMs,
                    completedAtMs
            );
        }
    }
}
