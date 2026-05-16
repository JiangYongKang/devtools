package com.devtools.gracefuldrain;

public class GracefulDrainException extends RuntimeException {
    private final String errorCode;
    private final String failedPhase;
    private final Boolean retryable;

    public GracefulDrainException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.failedPhase = null;
        this.retryable = false;
    }

    public GracefulDrainException(String errorCode, String message, String failedPhase, Boolean retryable) {
        super(message);
        this.errorCode = errorCode;
        this.failedPhase = failedPhase;
        this.retryable = retryable;
    }

    public GracefulDrainException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.failedPhase = null;
        this.retryable = false;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getFailedPhase() {
        return failedPhase;
    }

    public Boolean getRetryable() {
        return retryable;
    }
}
