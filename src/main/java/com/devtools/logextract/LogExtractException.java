package com.devtools.logextract;

public class LogExtractException extends RuntimeException {

    private final String errorCode;

    public LogExtractException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public LogExtractException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
