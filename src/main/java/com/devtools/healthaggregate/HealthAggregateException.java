package com.devtools.healthaggregate;

public class HealthAggregateException extends RuntimeException {
    private final String errorCode;

    public HealthAggregateException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public HealthAggregateException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
