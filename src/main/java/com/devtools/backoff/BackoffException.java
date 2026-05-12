package com.devtools.backoff;

public class BackoffException extends RuntimeException {

    private final String errorCode;

    public BackoffException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
