package com.devtools.circuitbox;

public class CircuitBreakerException extends RuntimeException {

    private final String errorCode;

    public CircuitBreakerException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public CircuitBreakerException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
