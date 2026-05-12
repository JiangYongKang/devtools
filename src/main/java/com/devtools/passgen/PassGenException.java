package com.devtools.passgen;

public class PassGenException extends RuntimeException {

    private final String errorCode;

    public PassGenException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public PassGenException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
