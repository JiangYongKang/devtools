package com.devtools.flakeid;

public class FlakeIdException extends RuntimeException {

    private final String errorCode;

    public FlakeIdException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public FlakeIdException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
