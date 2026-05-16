package com.devtools.gracefuldrain;

import java.util.List;
import java.util.Map;

public class DrainResult {
    private final DrainState finalState;
    private final boolean success;
    private final List<PhaseResult> phaseResults;
    private final int initialInFlightCount;
    private final int completedDuringDrain;
    private final int forceCanceledCount;
    private final int remainingInFlightCount;
    private final long totalDurationMs;
    private final Map<String, Long> phaseDurationHistogram;
    private final String failedPhase;
    private final String errorCode;
    private final String errorMessage;
    private final Boolean retryable;

    public DrainResult(DrainState finalState, boolean success,
                       List<PhaseResult> phaseResults,
                       int initialInFlightCount, int completedDuringDrain,
                       int forceCanceledCount, int remainingInFlightCount,
                       long totalDurationMs, Map<String, Long> phaseDurationHistogram,
                       String failedPhase, String errorCode, String errorMessage, Boolean retryable) {
        this.finalState = finalState;
        this.success = success;
        this.phaseResults = phaseResults;
        this.initialInFlightCount = initialInFlightCount;
        this.completedDuringDrain = completedDuringDrain;
        this.forceCanceledCount = forceCanceledCount;
        this.remainingInFlightCount = remainingInFlightCount;
        this.totalDurationMs = totalDurationMs;
        this.phaseDurationHistogram = phaseDurationHistogram;
        this.failedPhase = failedPhase;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.retryable = retryable;
    }

    public DrainState getFinalState() {
        return finalState;
    }

    public boolean isSuccess() {
        return success;
    }

    public List<PhaseResult> getPhaseResults() {
        return phaseResults;
    }

    public int getInitialInFlightCount() {
        return initialInFlightCount;
    }

    public int getCompletedDuringDrain() {
        return completedDuringDrain;
    }

    public int getForceCanceledCount() {
        return forceCanceledCount;
    }

    public int getRemainingInFlightCount() {
        return remainingInFlightCount;
    }

    public long getTotalDurationMs() {
        return totalDurationMs;
    }

    public Map<String, Long> getPhaseDurationHistogram() {
        return phaseDurationHistogram;
    }

    public String getFailedPhase() {
        return failedPhase;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public Boolean getRetryable() {
        return retryable;
    }
}
