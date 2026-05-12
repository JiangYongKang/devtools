package com.devtools.ratelimit;

public class RateLimitException extends RuntimeException {
    private final String errorCode;

    public RateLimitException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
