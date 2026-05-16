package com.devtools.gracefuldrain;

import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class GracefulDrainService {
    private final InFlightTaskRegistry taskRegistry;
    private final PhaseOrchestrator orchestrator;
    private final AtomicReference<DrainState> currentState;

    public GracefulDrainService() {
        this.taskRegistry = new InFlightTaskRegistry();
        this.orchestrator = new PhaseOrchestrator(taskRegistry);
        this.currentState = new AtomicReference<>(DrainState.IDLE);
    }

    public boolean registerTask(String taskKey) {
        return taskRegistry.registerTask(taskKey, null);
    }

    public boolean registerTask(String taskKey, java.util.concurrent.Future<?> future) {
        return taskRegistry.registerTask(taskKey, future);
    }

    public boolean completeTask(String taskKey) {
        return taskRegistry.completeTask(taskKey);
    }

    public int getInFlightCount() {
        return taskRegistry.getInFlightCount();
    }

    public List<String> getInFlightTaskKeys() {
        return taskRegistry.getInFlightTaskKeys();
    }

    public DrainState getCurrentState() {
        return currentState.get();
    }

    public DrainPhase getCurrentPhase() {
        return orchestrator.getCurrentPhase();
    }

    public DrainResult startDrain(Long globalDeadlineMs, Long waitInFlightTimeoutMs) {
        if (!currentState.compareAndSet(DrainState.IDLE, DrainState.STOPPING_NEW_TASKS)) {
            throw new GracefulDrainException("ALREADY_DRAINING",
                    "停机流程已在进行中，当前状态: " + currentState.get());
        }

        long startTime = System.currentTimeMillis();
        int initialInFlightCount = taskRegistry.getInFlightCount();

        try {
            if (globalDeadlineMs != null && globalDeadlineMs > GracefulDrainConfig.MAX_GLOBAL_DEADLINE_MS) {
                throw new GracefulDrainException("DEADLINE_TOO_LONG",
                        "全局截止时间超过上限 " + GracefulDrainConfig.MAX_GLOBAL_DEADLINE_MS);
            }

            if (waitInFlightTimeoutMs != null) {
                orchestrator.setPhaseTimeout(DrainPhase.WAIT_IN_FLIGHT, waitInFlightTimeoutMs);
            }

            currentState.set(DrainState.DRAINING_IN_FLIGHT);

            List<PhaseResult> phaseResults = orchestrator.executeAllPhases();

            long totalDurationMs = System.currentTimeMillis() - startTime;
            int remainingInFlight = taskRegistry.getInFlightCount();

            PhaseResult failedPhase = phaseResults.stream()
                    .filter(r -> !r.isSuccess())
                    .findFirst()
                    .orElse(null);

            Map<String, Long> histogram = new HashMap<>();
            for (PhaseResult result : phaseResults) {
                histogram.put(result.getPhase().name(), result.getDurationMs());
            }

            if (failedPhase != null) {
                currentState.set(DrainState.FAILED);
                return new DrainResult(
                        DrainState.FAILED,
                        false,
                        phaseResults,
                        initialInFlightCount,
                        initialInFlightCount - remainingInFlight,
                        0,
                        remainingInFlight,
                        totalDurationMs,
                        histogram,
                        failedPhase.getPhase().name(),
                        failedPhase.getErrorCode(),
                        failedPhase.getErrorMessage(),
                        true
                );
            }

            currentState.set(DrainState.COMPLETED);
            return new DrainResult(
                    DrainState.COMPLETED,
                    true,
                    phaseResults,
                    initialInFlightCount,
                    initialInFlightCount,
                    0,
                    0,
                    totalDurationMs,
                    histogram,
                    null,
                    null,
                    null,
                    null
            );

        } catch (GracefulDrainException e) {
            currentState.set(DrainState.FAILED);
            throw e;
        } catch (Exception e) {
            currentState.set(DrainState.FAILED);
            throw new GracefulDrainException("DRAIN_EXECUTION_ERROR",
                    "停机流程执行异常: " + e.getMessage(), e);
        }
    }

    public DrainResult forceCancel() {
        if (currentState.get() == DrainState.IDLE) {
            throw new GracefulDrainException("NOT_DRAINING", "未在进行停机流程");
        }

        currentState.set(DrainState.FORCE_CANCELING);

        int forceCanceledCount = taskRegistry.forceCancelAll();
        int remainingInFlight = taskRegistry.getInFlightCount();

        currentState.set(DrainState.COMPLETED);

        Map<String, Long> histogram = new HashMap<>();
        histogram.put("FORCE_CANCEL_ONLY", 0L);

        return new DrainResult(
                DrainState.COMPLETED,
                true,
                List.of(),
                remainingInFlight + forceCanceledCount,
                0,
                forceCanceledCount,
                remainingInFlight,
                0,
                histogram,
                null,
                null,
                null,
                null
        );
    }

    public void reset() {
        taskRegistry.clear();
        orchestrator.reset();
        currentState.set(DrainState.IDLE);
    }

    public boolean isAcceptingNewTasks() {
        return taskRegistry.isAcceptingNewTasks();
    }

    public List<PhaseResult> getPhaseResults() {
        return orchestrator.getPhaseResults();
    }
}
