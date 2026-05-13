package com.devtools.batchshard;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

public class BatchShardScheduler<T> {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_PARALLELISM_ILLEGAL = "PARALLELISM_ILLEGAL";
    private static final String ERROR_CODE_SHARD_OVERFLOW = "SHARD_OVERFLOW";
    private static final String ERROR_CODE_TOTAL_ELEMENTS_EXCEEDED = "TOTAL_ELEMENTS_EXCEEDED";
    private static final String ERROR_CODE_ELEMENT_PAYLOAD_TOO_LARGE = "ELEMENT_PAYLOAD_TOO_LARGE";
    private static final String ERROR_CODE_JOB_NOT_FOUND = "JOB_NOT_FOUND";
    private static final String ERROR_CODE_JOB_ALREADY_COMPLETED = "JOB_ALREADY_COMPLETED";

    private final BatchShardConfig config;
    private final ShardStrategy shardStrategy;
    private final ConcurrentMap<String, JobState> jobStates;

    public BatchShardScheduler(BatchShardConfig config) {
        this(config, new ConsistentHashShardStrategy());
    }

    public BatchShardScheduler(BatchShardConfig config, ShardStrategy shardStrategy) {
        if (config == null) {
            throw new BatchShardException(ERROR_CODE_NULL_INPUT, "config cannot be null");
        }
        if (shardStrategy == null) {
            throw new BatchShardException(ERROR_CODE_NULL_INPUT, "shardStrategy cannot be null");
        }
        this.config = config;
        this.shardStrategy = shardStrategy;
        this.jobStates = new ConcurrentHashMap<>();
    }

    public String submit(List<BatchShardElement<T>> elements, int requestedParallelism, int requestedShardCount,
                         ShardWorker<T> worker, JobProgressCallback progressCallback) {
        validateInput(elements, requestedParallelism, requestedShardCount);

        String jobId = UUID.randomUUID().toString();
        List<BatchShard<T>> shards = shardStrategy.partition(elements, requestedShardCount, config.shardSalt());
        List<ShardProgress> shardProgresses = new ArrayList<>(shards.size());
        for (BatchShard<T> shard : shards) {
            shardProgresses.add(ShardProgress.pending(shard.shardIndex(), shard.size()));
        }

        int effectiveParallelism = Math.min(requestedParallelism, config.maxParallelism());
        JobState jobState = new JobState(jobId, shards.size(), elements.size(), shardProgresses, worker,
                progressCallback, effectiveParallelism);
        jobStates.put(jobId, jobState);

        startJob(jobState, shards, worker);
        return jobId;
    }

    public JobProgress getProgress(String jobId) {
        JobState state = jobStates.get(jobId);
        if (state == null) {
            throw new BatchShardException(ERROR_CODE_JOB_NOT_FOUND, "Job not found: " + jobId);
        }
        return state.getCurrentProgress();
    }

    public boolean cancel(String jobId) {
        JobState state = jobStates.get(jobId);
        if (state == null) {
            throw new BatchShardException(ERROR_CODE_JOB_NOT_FOUND, "Job not found: " + jobId);
        }

        JobStatus currentStatus = state.getCurrentProgress().status();
        if (currentStatus == JobStatus.SUCCESS || currentStatus == JobStatus.FAILED ||
                currentStatus == JobStatus.PARTIAL_SUCCESS || currentStatus == JobStatus.CANCELLED ||
                currentStatus == JobStatus.TIMEOUT) {
            throw new BatchShardException(ERROR_CODE_JOB_ALREADY_COMPLETED,
                    "Job already completed with status: " + currentStatus);
        }

        return state.cancel();
    }

    private void validateInput(List<BatchShardElement<T>> elements, int requestedParallelism, int requestedShardCount) {
        if (elements == null) {
            throw new BatchShardException(ERROR_CODE_NULL_INPUT, "elements cannot be null");
        }

        if (requestedParallelism <= 0 || requestedParallelism > config.maxParallelism()) {
            throw new BatchShardException(ERROR_CODE_PARALLELISM_ILLEGAL,
                    "Parallelism must be between 1 and " + config.maxParallelism() + ", requested: " + requestedParallelism,
                    config.maxParallelism());
        }

        if (requestedShardCount <= 0 || requestedShardCount > config.maxShardCount()) {
            throw new BatchShardException(ERROR_CODE_SHARD_OVERFLOW,
                    "Shard count must be between 1 and " + config.maxShardCount() + ", requested: " + requestedShardCount,
                    config.maxShardCount());
        }

        if (elements.size() > config.maxTotalElements()) {
            throw new BatchShardException(ERROR_CODE_TOTAL_ELEMENTS_EXCEEDED,
                    "Total elements exceeds maximum of " + config.maxTotalElements() + ", requested: " + elements.size(),
                    config.maxTotalElements());
        }

        for (int i = 0; i < elements.size(); i++) {
            BatchShardElement<T> element = elements.get(i);
            if (element == null) {
                throw new BatchShardException(ERROR_CODE_NULL_INPUT, "Element at index " + i + " is null");
            }
            if (element.payload() != null) {
                int payloadSize = element.payload().toString().getBytes(StandardCharsets.UTF_8).length;
                if (payloadSize > config.maxElementPayloadBytes()) {
                    throw new BatchShardException(ERROR_CODE_ELEMENT_PAYLOAD_TOO_LARGE,
                            "Element payload at index " + i + " exceeds maximum of " + config.maxElementPayloadBytes() + " bytes",
                            config.maxElementPayloadBytes());
                }
            }
        }
    }

    private void startJob(JobState jobState, List<BatchShard<T>> shards, ShardWorker<T> worker) {
        jobState.setStatus(JobStatus.RUNNING);
        notifyProgress(jobState);

        ExecutorService executor = config.executor();
        int parallelism = jobState.getEffectiveParallelism();

        for (BatchShard<T> shard : shards) {
            if (shard.elements().isEmpty()) {
                jobState.markShardEmpty(shard.shardIndex());
                continue;
            }
            jobState.scheduleShard(shard, worker, executor);
        }

        jobState.waitForCompletion(config.jobTimeoutMs(), config.shardTimeoutMs());
    }

    private void notifyProgress(JobState jobState) {
        JobProgressCallback callback = jobState.getProgressCallback();
        if (callback != null) {
            try {
                callback.onProgress(jobState.getCurrentProgress());
            } catch (Exception e) {
                // 进度回调异常不影响作业执行
            }
        }
    }

    private class JobState {
        private final String jobId;
        private final int totalShards;
        private final int totalElements;
        private final List<AtomicReference<ShardProgress>> shardProgresses;
        private final ShardWorker<T> worker;
        private final JobProgressCallback progressCallback;
        private final int effectiveParallelism;
        private final AtomicReference<JobStatus> jobStatus;
        private final AtomicInteger completedShards;
        private final AtomicInteger failedShards;
        private final AtomicInteger cancelledShards;
        private final AtomicInteger processedElements;
        private final AtomicBoolean cancelled;
        private final Instant startedAt;
        private final CountDownLatch completionLatch;
        private final ConcurrentMap<Integer, ShardExecution> shardExecutions;

        public JobState(String jobId, int totalShards, int totalElements, List<ShardProgress> initialProgresses,
                        ShardWorker<T> worker, JobProgressCallback progressCallback, int effectiveParallelism) {
            this.jobId = jobId;
            this.totalShards = totalShards;
            this.totalElements = totalElements;
            this.shardProgresses = new ArrayList<>(totalShards);
            for (ShardProgress p : initialProgresses) {
                this.shardProgresses.add(new AtomicReference<>(p));
            }
            this.worker = worker;
            this.progressCallback = progressCallback;
            this.effectiveParallelism = effectiveParallelism;
            this.jobStatus = new AtomicReference<>(JobStatus.ACCEPTED);
            this.completedShards = new AtomicInteger(0);
            this.failedShards = new AtomicInteger(0);
            this.cancelledShards = new AtomicInteger(0);
            this.processedElements = new AtomicInteger(0);
            this.cancelled = new AtomicBoolean(false);
            this.startedAt = Instant.now();
            this.completionLatch = new CountDownLatch(1);
            this.shardExecutions = new ConcurrentHashMap<>();
        }

        public String getJobId() {
            return jobId;
        }

        public int getEffectiveParallelism() {
            return effectiveParallelism;
        }

        public JobProgressCallback getProgressCallback() {
            return progressCallback;
        }

        public void setStatus(JobStatus status) {
            this.jobStatus.set(status);
        }

        public boolean isCancelled() {
            return cancelled.get();
        }

        public boolean cancel() {
            if (cancelled.compareAndSet(false, true)) {
                for (ShardExecution execution : shardExecutions.values()) {
                    execution.cancel();
                }
                return true;
            }
            return false;
        }

        public void markShardEmpty(int shardIndex) {
            updateShardProgress(shardIndex, ShardProgress.success(
                    shardIndex, 0, 0, Instant.now(), Instant.now()));
            completedShards.incrementAndGet();
            checkCompletion();
        }

        public void scheduleShard(BatchShard<T> shard, ShardWorker<T> worker, ExecutorService executor) {
            ShardExecution execution = new ShardExecution(this, shard);
            shardExecutions.put(shard.shardIndex(), execution);
            executor.submit(() -> execution.run());
        }

        public void updateShardProgress(int shardIndex, ShardProgress progress) {
            if (shardIndex >= 0 && shardIndex < shardProgresses.size()) {
                shardProgresses.get(shardIndex).set(progress);
            }
        }

        public void onShardCompleted(int shardIndex, int processedCount) {
            processedElements.addAndGet(processedCount);
            completedShards.incrementAndGet();
            checkCompletion();
        }

        public void onShardFailed(int shardIndex, int processedCount, String errorMessage) {
            processedElements.addAndGet(processedCount);
            failedShards.incrementAndGet();
            checkCompletion();
        }

        public void onShardCancelled(int shardIndex, int processedCount) {
            processedElements.addAndGet(processedCount);
            cancelledShards.incrementAndGet();
            checkCompletion();
        }

        public void onShardTimeout(int shardIndex, int processedCount) {
            processedElements.addAndGet(processedCount);
            failedShards.incrementAndGet();
            checkCompletion();
        }

        private void checkCompletion() {
            int finished = completedShards.get() + failedShards.get() + cancelledShards.get();
            if (finished >= totalShards) {
                JobStatus finalStatus;
                String errorMessage = null;

                if (cancelled.get()) {
                    finalStatus = JobStatus.CANCELLED;
                    errorMessage = "Job cancelled";
                } else if (failedShards.get() > 0 && completedShards.get() > 0) {
                    finalStatus = JobStatus.PARTIAL_SUCCESS;
                } else if (failedShards.get() > 0) {
                    finalStatus = JobStatus.FAILED;
                    errorMessage = "All shards failed";
                } else {
                    finalStatus = JobStatus.SUCCESS;
                }

                jobStatus.set(finalStatus);
                notifyProgress(this);
                completionLatch.countDown();
            } else {
                notifyProgress(this);
            }
        }

        public JobProgress getCurrentProgress() {
            List<ShardProgress> progresses = new ArrayList<>(shardProgresses.size());
            for (AtomicReference<ShardProgress> ref : shardProgresses) {
                progresses.add(ref.get());
            }

            return new JobProgress(
                    jobId,
                    jobStatus.get(),
                    totalShards,
                    completedShards.get(),
                    failedShards.get(),
                    cancelledShards.get(),
                    totalElements,
                    processedElements.get(),
                    progresses,
                    startedAt,
                    (completionLatch.getCount() == 0) ? Instant.now() : null,
                    (completionLatch.getCount() == 0 && jobStatus.get() != JobStatus.SUCCESS) ?
                            (jobStatus.get() == JobStatus.CANCELLED ? "Job cancelled" : "Some shards failed") : null
            );
        }

        public void waitForCompletion(long jobTimeoutMs, long shardTimeoutMs) {
            try {
                boolean completed = completionLatch.await(jobTimeoutMs, TimeUnit.MILLISECONDS);
                if (!completed) {
                    cancelled.set(true);
                    for (ShardExecution execution : shardExecutions.values()) {
                        execution.timeout();
                    }
                    jobStatus.set(JobStatus.TIMEOUT);
                    notifyProgress(this);
                    completionLatch.countDown();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                cancelled.set(true);
                jobStatus.set(JobStatus.CANCELLED);
                notifyProgress(this);
            }
        }
    }

    private class ShardExecution {
        private final JobState jobState;
        private final BatchShard<T> shard;
        private final AtomicBoolean cancelled;
        private final AtomicBoolean timedOut;
        private final AtomicInteger processedCount;
        private volatile Thread executingThread;

        public ShardExecution(JobState jobState, BatchShard<T> shard) {
            this.jobState = jobState;
            this.shard = shard;
            this.cancelled = new AtomicBoolean(false);
            this.timedOut = new AtomicBoolean(false);
            this.processedCount = new AtomicInteger(0);
        }

        public void run() {
            if (jobState.isCancelled() || cancelled.get()) {
                markCancelled(0);
                return;
            }

            executingThread = Thread.currentThread();
            Instant startTime = Instant.now();

            try {
                jobState.updateShardProgress(shard.shardIndex(),
                        ShardProgress.running(shard.shardIndex(), 0, shard.size(), startTime));

                ShardWorker<T> worker = jobState.worker;
                if (worker == null) {
                    throw new IllegalStateException("Worker is null");
                }

                worker.process(shard.elements(), processed -> {
                    if (cancelled.get() || jobState.isCancelled()) {
                        throw new RuntimeException("Cancelled");
                    }
                    processedCount.set(processed);
                    jobState.updateShardProgress(shard.shardIndex(),
                            ShardProgress.running(shard.shardIndex(), processed, shard.size(), startTime));
                });

                if (cancelled.get() || jobState.isCancelled()) {
                    markCancelled(processedCount.get());
                } else {
                    markSuccess(startTime);
                }
            } catch (Exception e) {
                if (cancelled.get() || jobState.isCancelled()) {
                    markCancelled(processedCount.get());
                } else if (timedOut.get()) {
                    markTimeout(startTime);
                } else {
                    markFailed(startTime, e.getMessage());
                }
            } finally {
                executingThread = null;
            }
        }

        public void cancel() {
            if (cancelled.compareAndSet(false, true)) {
                Thread t = executingThread;
                if (t != null) {
                    t.interrupt();
                }
            }
        }

        public void timeout() {
            if (timedOut.compareAndSet(false, true)) {
                cancel();
            }
        }

        private void markSuccess(Instant startTime) {
            Instant endTime = Instant.now();
            int count = processedCount.get() > 0 ? processedCount.get() : shard.size();
            jobState.updateShardProgress(shard.shardIndex(),
                    ShardProgress.success(shard.shardIndex(), count, shard.size(), startTime, endTime));
            jobState.onShardCompleted(shard.shardIndex(), count);
        }

        private void markFailed(Instant startTime, String errorMessage) {
            Instant endTime = Instant.now();
            jobState.updateShardProgress(shard.shardIndex(),
                    ShardProgress.failed(shard.shardIndex(), processedCount.get(), shard.size(),
                            errorMessage != null ? errorMessage : "Unknown error", startTime, endTime));
            jobState.onShardFailed(shard.shardIndex(), processedCount.get(), errorMessage);
        }

        private void markCancelled(int processed) {
            Instant endTime = Instant.now();
            jobState.updateShardProgress(shard.shardIndex(),
                    ShardProgress.cancelled(shard.shardIndex(), processed, shard.size(), Instant.now(), endTime));
            jobState.onShardCancelled(shard.shardIndex(), processed);
        }

        private void markTimeout(Instant startTime) {
            Instant endTime = Instant.now();
            jobState.updateShardProgress(shard.shardIndex(),
                    ShardProgress.timeout(shard.shardIndex(), processedCount.get(), shard.size(), startTime, endTime));
            jobState.onShardTimeout(shard.shardIndex(), processedCount.get());
        }
    }
}
