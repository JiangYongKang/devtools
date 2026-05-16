package com.devtools.gracefuldrain;

public class PhaseResult {
    private final DrainPhase phase;
    private final boolean success;
    private final long durationMs;
    private final String errorCode;
    private final String errorMessage;

    public PhaseResult(DrainPhase phase, boolean success, long durationMs) {
        this.phase = phase;
        this.success = success;
        this.durationMs = durationMs;
        this.errorCode = null;
        this.errorMessage = null;
    }

    public PhaseResult(DrainPhase phase, boolean success, long durationMs, String errorCode, String errorMessage) {
        this.phase = phase;
        this.success = success;
        this.durationMs = durationMs;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
    }

    public DrainPhase getPhase() {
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
