package com.devtools.uuidtool;

public class UuidException extends RuntimeException {

    private final String errorCode;

    public UuidException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public UuidException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
