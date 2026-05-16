package com.devtools.logringbuffer;

public class LogRingBufferException extends RuntimeException {
    private final String errorCode;
    private final Long maxAllowed;

    public LogRingBufferException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.maxAllowed = null;
    }

    public LogRingBufferException(String errorCode, String message, Long maxAllowed) {
        super(message);
        this.errorCode = errorCode;
        this.maxAllowed = maxAllowed;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public Long getMaxAllowed() {
        return maxAllowed;
    }
}
