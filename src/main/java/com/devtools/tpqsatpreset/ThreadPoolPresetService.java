package com.devtools.tpqsatpreset;

import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

@Service
public class ThreadPoolPresetService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_INVALID_PRESET = "INVALID_PRESET";
    private static final String ERROR_CODE_POOL_SHUTDOWN = "POOL_SHUTDOWN";
    private static final String ERROR_CODE_SUBMIT_TIMEOUT = "SUBMIT_TIMEOUT";
    private static final String ERROR_CODE_REJECTED = "REJECTED_EXECUTION";

    private static final long DEFAULT_SYNC_TIMEOUT_MS = 5000L;
    private static final int MAX_DEGRADATION_LEVELS = 5;

    private final Map<ThreadPoolPreset, ThreadPoolExecutor> executorMap = new ConcurrentHashMap<>();
    private final Map<ThreadPoolPreset, MetricsWindow> metricsMap = new ConcurrentHashMap<>();
    private final Map<ThreadPoolPreset, ReentrantLock> poolLocks = new ConcurrentHashMap<>();
    private final Map<ThreadPoolPreset, Boolean> shutdownFlags = new ConcurrentHashMap<>();

    public ThreadPoolPresetService() {
        for (ThreadPoolPreset preset : ThreadPoolPreset.values()) {
            poolLocks.put(preset, new ReentrantLock());
            metricsMap.put(preset, new MetricsWindow());
            shutdownFlags.put(preset, false);
        }
    }

    public boolean submitSync(String presetName, Runnable task, Long timeoutMs) {
        if (presetName == null || task == null) {
            throw new ThreadPoolPresetException(ERROR_CODE_NULL_INPUT, "Preset name and task cannot be null");
        }

        ThreadPoolPreset preset = parsePreset(presetName);
        checkPoolNotShutdown(preset);
        ThreadPoolExecutor executor = getOrCreateExecutor(preset);
        MetricsWindow metrics = metricsMap.get(preset);

        long actualTimeout = timeoutMs != null ? timeoutMs : DEFAULT_SYNC_TIMEOUT_MS;
        metrics.incrementSubmission();

        try {
            Future<?> future = executor.submit(task);
            future.get(actualTimeout, TimeUnit.MILLISECONDS);
            return true;
        } catch (TimeoutException e) {
            metrics.incrementRejection();
            throw new ThreadPoolPresetException(ERROR_CODE_SUBMIT_TIMEOUT,
                    "Submit timed out after " + actualTimeout + "ms for preset: " + presetName);
        } catch (ExecutionException | InterruptedException e) {
            if (e.getCause() instanceof RejectedExecutionException) {
                metrics.incrementRejection();
                throw new ThreadPoolPresetException(ERROR_CODE_REJECTED,
                        "Task rejected for preset: " + presetName);
            }
            throw new ThreadPoolPresetException(ERROR_CODE_REJECTED,
                    "Task execution failed: " + e.getMessage());
        } catch (RejectedExecutionException e) {
            metrics.incrementRejection();
            throw new ThreadPoolPresetException(ERROR_CODE_REJECTED,
                    "Queue saturated for preset: " + presetName);
        }
    }

    public boolean submitAsync(String presetName, Runnable task) {
        if (presetName == null || task == null) {
            throw new ThreadPoolPresetException(ERROR_CODE_NULL_INPUT, "Preset name and task cannot be null");
        }

        ThreadPoolPreset preset = parsePreset(presetName);
        checkPoolNotShutdown(preset);
        ThreadPoolExecutor executor = getOrCreateExecutor(preset);
        MetricsWindow metrics = metricsMap.get(preset);

        metrics.incrementSubmission();

        try {
            executor.execute(task);
            return true;
        } catch (RejectedExecutionException e) {
            metrics.incrementRejection();
            throw new ThreadPoolPresetException(ERROR_CODE_REJECTED,
                    "Queue saturated for preset: " + presetName);
        }
    }

    public HealthResult getHealth(String presetName) {
        if (presetName == null) {
            throw new ThreadPoolPresetException(ERROR_CODE_NULL_INPUT, "Preset name cannot be null");
        }

        ThreadPoolPreset preset = parsePreset(presetName);
        ThreadPoolExecutor executor = getOrCreateExecutor(preset);
        MetricsWindow metrics = metricsMap.get(preset);

        int queueSize = executor.getQueue().size();
        int queueCapacity = preset.getQueueCapacity();
        double queueLevel = queueCapacity > 0 ? (double) queueSize / queueCapacity : 0.0;
        double rejectionRate = metrics.getRejectionRate();

        int suggestedDegradation = calculateDegradationLevel(queueLevel, rejectionRate);

        return new HealthResult(
                presetName,
                preset.getCorePoolSize(),
                preset.getMaxPoolSize(),
                executor.getPoolSize(),
                executor.getActiveCount(),
                queueSize,
                queueCapacity,
                queueLevel,
                metrics.getRejectionCount(),
                metrics.getSubmissionCount(),
                rejectionRate,
                metrics.getWindowResetMs(),
                Boolean.TRUE.equals(shutdownFlags.get(preset)),
                suggestedDegradation
        );
    }

    public void shutdownPool(String presetName) {
        if (presetName == null) {
            throw new ThreadPoolPresetException(ERROR_CODE_NULL_INPUT, "Preset name cannot be null");
        }

        ThreadPoolPreset preset = parsePreset(presetName);
        ReentrantLock lock = poolLocks.get(preset);
        lock.lock();
        try {
            shutdownFlags.put(preset, true);
            ThreadPoolExecutor executor = executorMap.get(preset);
            if (executor != null && !executor.isShutdown()) {
                executor.shutdown();
            }
        } finally {
            lock.unlock();
        }
    }

    public void resetMetrics(String presetName) {
        if (presetName == null) {
            throw new ThreadPoolPresetException(ERROR_CODE_NULL_INPUT, "Preset name cannot be null");
        }

        ThreadPoolPreset preset = parsePreset(presetName);
        MetricsWindow metrics = metricsMap.get(preset);
        metrics.reset();
    }

    private ThreadPoolPreset parsePreset(String presetName) {
        try {
            return ThreadPoolPreset.valueOf(presetName);
        } catch (IllegalArgumentException e) {
            throw new ThreadPoolPresetException(ERROR_CODE_INVALID_PRESET,
                    "Invalid preset name: " + presetName + ". Valid presets: " +
                    java.util.Arrays.toString(ThreadPoolPreset.values()));
        }
    }

    private ThreadPoolExecutor getOrCreateExecutor(ThreadPoolPreset preset) {
        ThreadPoolExecutor executor = executorMap.get(preset);
        if (executor != null) {
            return executor;
        }

        ReentrantLock lock = poolLocks.get(preset);
        lock.lock();
        try {
            executor = executorMap.get(preset);
            if (executor == null) {
                executor = createExecutor(preset);
                executorMap.put(preset, executor);
            }
            return executor;
        } finally {
            lock.unlock();
        }
    }

    private ThreadPoolExecutor createExecutor(ThreadPoolPreset preset) {
        BlockingQueue<Runnable> queue = new ArrayBlockingQueue<>(preset.getQueueCapacity());
        RejectedExecutionHandler rejectionHandler = createRejectionHandler(preset);

        return new ThreadPoolExecutor(
                preset.getCorePoolSize(),
                preset.getMaxPoolSize(),
                preset.getKeepAliveMs(),
                TimeUnit.MILLISECONDS,
                queue,
                new NamedThreadFactory(preset.name()),
                rejectionHandler
        );
    }

    private RejectedExecutionHandler createRejectionHandler(ThreadPoolPreset preset) {
        return switch (preset.getRejectionStrategy()) {
            case ABORT -> new ThreadPoolExecutor.AbortPolicy();
            case CALLER_RUNS -> new ThreadPoolExecutor.CallerRunsPolicy();
            case DISCARD_OLDEST -> new ThreadPoolExecutor.DiscardOldestPolicy();
            case DISCARD -> new ThreadPoolExecutor.DiscardPolicy();
        };
    }

    private void checkPoolNotShutdown(ThreadPoolPreset preset) {
        if (Boolean.TRUE.equals(shutdownFlags.get(preset))) {
            throw new ThreadPoolPresetException(ERROR_CODE_POOL_SHUTDOWN,
                    "Thread pool is shutdown for preset: " + preset.name());
        }
    }

    private int calculateDegradationLevel(double queueLevel, double rejectionRate) {
        if (rejectionRate > 0.5 || queueLevel > 0.9) return 4;
        if (rejectionRate > 0.3 || queueLevel > 0.75) return 3;
        if (rejectionRate > 0.1 || queueLevel > 0.5) return 2;
        if (rejectionRate > 0.05 || queueLevel > 0.25) return 1;
        return 0;
    }

    private static class NamedThreadFactory implements ThreadFactory {
        private final AtomicInteger counter = new AtomicInteger(0);
        private final String prefix;

        NamedThreadFactory(String prefix) {
            this.prefix = prefix;
        }

        @Override
        public Thread newThread(Runnable r) {
            return new Thread(r, prefix + "-thread-" + counter.incrementAndGet());
        }
    }

    public static long getDefaultSyncTimeoutMs() {
        return DEFAULT_SYNC_TIMEOUT_MS;
    }

    public static int getMaxDegradationLevels() {
        return MAX_DEGRADATION_LEVELS;
    }

    public record HealthResult(
            String presetName,
            int corePoolSize,
            int maxPoolSize,
            int currentPoolSize,
            int activeThreads,
            int queueSize,
            int queueCapacity,
            double queueLevel,
            long rejectionCount,
            long submissionCount,
            double rejectionRate,
            long windowResetMs,
            boolean shutdown,
            int suggestedDegradationLevel
    ) {}
}
