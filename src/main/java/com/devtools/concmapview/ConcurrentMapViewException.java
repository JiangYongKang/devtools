package com.devtools.concmapview;

public class ConcurrentMapViewException extends RuntimeException {
    private final String errorCode;

    public ConcurrentMapViewException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public ConcurrentMapViewException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
