package com.devtools.gracefuldrain.api;

import java.util.List;
import java.util.Map;

public class DrainApiResponse<T> {
    private final boolean success;
    private final T data;
    private final String errorCode;
    private final String errorMessage;
    private final String failedPhase;
    private final Boolean retryable;

    private DrainApiResponse(boolean success, T data, String errorCode, String errorMessage, String failedPhase, Boolean retryable) {
        this.success = success;
        this.data = data;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.failedPhase = failedPhase;
        this.retryable = retryable;
    }

    public static <T> DrainApiResponse<T> success(T data) {
        return new DrainApiResponse<>(true, data, null, null, null, null);
    }

    public static <T> DrainApiResponse<T> error(String errorCode, String errorMessage) {
        return new DrainApiResponse<>(false, null, errorCode, errorMessage, null, null);
    }

    public static <T> DrainApiResponse<T> error(String errorCode, String errorMessage, String failedPhase, Boolean retryable) {
        return new DrainApiResponse<>(false, null, errorCode, errorMessage, failedPhase, retryable);
    }

    public boolean isSuccess() {
        return success;
    }

    public T getData() {
        return data;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public String getFailedPhase() {
        return failedPhase;
    }

    public Boolean getRetryable() {
        return retryable;
    }

    public static class DrainStatusData {
        private final String state;
        private final String currentPhase;
        private final int inFlightCount;
        private final boolean acceptingNewTasks;
        private final List<String> inFlightTaskKeys;

        public DrainStatusData(String state, String currentPhase, int inFlightCount, boolean acceptingNewTasks, List<String> inFlightTaskKeys) {
            this.state = state;
            this.currentPhase = currentPhase;
            this.inFlightCount = inFlightCount;
            this.acceptingNewTasks = acceptingNewTasks;
            this.inFlightTaskKeys = inFlightTaskKeys;
        }

        public String getState() {
            return state;
        }

        public String getCurrentPhase() {
            return currentPhase;
        }

        public int getInFlightCount() {
            return inFlightCount;
        }

        public boolean isAcceptingNewTasks() {
            return acceptingNewTasks;
        }

        public List<String> getInFlightTaskKeys() {
            return inFlightTaskKeys;
        }
    }

    public static class DrainResultData {
        private final String finalState;
        private final boolean success;
        private final int initialInFlightCount;
        private final int completedDuringDrain;
        private final int forceCanceledCount;
        private final int remainingInFlightCount;
        private final long totalDurationMs;
        private final Map<String, Long> phaseDurationHistogram;
        private final List<PhaseResultData> phaseResults;

        public DrainResultData(String finalState, boolean success, int initialInFlightCount,
                               int completedDuringDrain, int forceCanceledCount, int remainingInFlightCount,
                               long totalDurationMs, Map<String, Long> phaseDurationHistogram,
                               List<PhaseResultData> phaseResults) {
            this.finalState = finalState;
            this.success = success;
            this.initialInFlightCount = initialInFlightCount;
            this.completedDuringDrain = completedDuringDrain;
            this.forceCanceledCount = forceCanceledCount;
            this.remainingInFlightCount = remainingInFlightCount;
            this.totalDurationMs = totalDurationMs;
            this.phaseDurationHistogram = phaseDurationHistogram;
            this.phaseResults = phaseResults;
        }

        public String getFinalState() {
            return finalState;
        }

        public boolean isSuccess() {
            return success;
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

        public List<PhaseResultData> getPhaseResults() {
            return phaseResults;
        }
    }

    public static class PhaseResultData {
        private final String phase;
        private final boolean success;
        private final long durationMs;
        private final String errorCode;
        private final String errorMessage;

        public PhaseResultData(String phase, boolean success, long durationMs, String errorCode, String errorMessage) {
            this.phase = phase;
            this.success = success;
            this.durationMs = durationMs;
            this.errorCode = errorCode;
            this.errorMessage = errorMessage;
        }

        public String getPhase() {
            return phase;
        }

        public boolean isSuccess() {
            return success;
        }

        public long getDurationMs() {
            return durationMs;
        }

        public String getErrorCode() {
            return errorCode;
        }

        public String getErrorMessage() {
            return errorMessage;
        }
    }

    public static class TaskRegistrationData {
        private final boolean registered;
        private final String taskKey;

        public TaskRegistrationData(boolean registered, String taskKey) {
            this.registered = registered;
            this.taskKey = taskKey;
        }

        public boolean isRegistered() {
            return registered;
        }

        public String getTaskKey() {
            return taskKey;
        }
    }
}
