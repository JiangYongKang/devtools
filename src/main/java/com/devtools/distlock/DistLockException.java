package com.devtools.distlock;

public class DistLockException extends RuntimeException {

    private final String errorCode;

    public DistLockException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public DistLockException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
