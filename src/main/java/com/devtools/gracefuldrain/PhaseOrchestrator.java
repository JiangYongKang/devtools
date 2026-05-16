package com.devtools.gracefuldrain;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

public class PhaseOrchestrator {
    private final List<DrainPhase> phaseOrder;
    private final Map<DrainPhase, List<DrainPhase>> dependencies;
    private final Map<DrainPhase, Long> phaseTimeouts;
    private final AtomicReference<DrainPhase> currentPhase;
    private final List<PhaseResult> phaseResults;
    private final InFlightTaskRegistry taskRegistry;

    public PhaseOrchestrator(InFlightTaskRegistry taskRegistry) {
        this.taskRegistry = taskRegistry;
        this.phaseOrder = List.of(
                DrainPhase.PREPARE,
                DrainPhase.STOP_NEW_TASKS,
                DrainPhase.WAIT_IN_FLIGHT,
                DrainPhase.FORCE_CANCEL,
                DrainPhase.FINALIZE
        );
        this.dependencies = new ConcurrentHashMap<>();
        this.phaseTimeouts = new ConcurrentHashMap<>();
        this.currentPhase = new AtomicReference<>(null);
        this.phaseResults = new ArrayList<>();

        for (DrainPhase phase : DrainPhase.values()) {
            phaseTimeouts.put(phase, phase.getDefaultTimeoutMs());
        }

        dependencies.put(DrainPhase.STOP_NEW_TASKS, List.of(DrainPhase.PREPARE));
        dependencies.put(DrainPhase.WAIT_IN_FLIGHT, List.of(DrainPhase.STOP_NEW_TASKS));
        dependencies.put(DrainPhase.FORCE_CANCEL, List.of(DrainPhase.WAIT_IN_FLIGHT));
        dependencies.put(DrainPhase.FINALIZE, List.of(DrainPhase.FORCE_CANCEL));
    }

    public void setPhaseTimeout(DrainPhase phase, long timeoutMs) {
        if (timeoutMs <= 0) {
            throw new GracefulDrainException("INVALID_TIMEOUT", "超时时间必须大于0");
        }
        phaseTimeouts.put(phase, timeoutMs);
    }

    public List<PhaseResult> executeAllPhases() {
        phaseResults.clear();

        for (DrainPhase phase : phaseOrder) {
            if (!checkDependencies(phase)) {
                throw new GracefulDrainException("CYCLIC_DEPENDENCY",
                        "阶段依赖关系存在循环或前置阶段未完成", phase.name(), true);
            }

            currentPhase.set(phase);
            PhaseResult result = executePhase(phase);
            phaseResults.add(result);

            if (!result.isSuccess()) {
                break;
            }
        }

        currentPhase.set(null);
        return new ArrayList<>(phaseResults);
    }

    private boolean checkDependencies(DrainPhase phase) {
        List<DrainPhase> deps = dependencies.get(phase);
        if (deps == null || deps.isEmpty()) {
            return true;
        }

        for (DrainPhase dep : deps) {
            boolean depCompleted = phaseResults.stream()
                    .anyMatch(r -> r.getPhase() == dep && r.isSuccess());
            if (!depCompleted) {
                return false;
            }
        }
        return true;
    }

    private PhaseResult executePhase(DrainPhase phase) {
        long startTime = System.currentTimeMillis();
        long timeout = phaseTimeouts.get(phase);

        try {
            Supplier<Boolean> phaseAction = getPhaseAction(phase);
            boolean completed = waitForPhase(phaseAction, timeout);

            long duration = System.currentTimeMillis() - startTime;

            if (completed) {
                return new PhaseResult(phase, true, duration);
            } else {
                return new PhaseResult(phase, false, duration,
                        "PHASE_TIMEOUT", "阶段执行超时: " + phase.name());
            }
        } catch (Exception e) {
            long duration = System.currentTimeMillis() - startTime;
            String errorCode = e instanceof GracefulDrainException ?
                    ((GracefulDrainException) e).getErrorCode() : "PHASE_EXECUTION_ERROR";
            return new PhaseResult(phase, false, duration, errorCode, e.getMessage());
        }
    }

    private Supplier<Boolean> getPhaseAction(DrainPhase phase) {
        return switch (phase) {
            case PREPARE -> () -> true;
            case STOP_NEW_TASKS -> () -> {
                taskRegistry.stopAcceptingNewTasks();
                return true;
            };
            case WAIT_IN_FLIGHT -> () -> taskRegistry.getInFlightCount() == 0;
            case FORCE_CANCEL -> () -> {
                taskRegistry.forceCancelAll();
                return true;
            };
            case FINALIZE -> () -> true;
        };
    }

    private boolean waitForPhase(Supplier<Boolean> action, long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        long pollInterval = GracefulDrainConfig.POLL_INTERVAL_MS;

        while (System.currentTimeMillis() < deadline) {
            if (action.get()) {
                return true;
            }
            Thread.sleep(Math.min(pollInterval, deadline - System.currentTimeMillis()));
        }

        return action.get();
    }

    public DrainPhase getCurrentPhase() {
        return currentPhase.get();
    }

    public List<PhaseResult> getPhaseResults() {
        return new ArrayList<>(phaseResults);
    }

    public void reset() {
        currentPhase.set(null);
        phaseResults.clear();
    }
}
