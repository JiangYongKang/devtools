package com.devtools.cron;

public class CronException extends RuntimeException {

    private final String errorCode;

    public CronException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public CronException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
