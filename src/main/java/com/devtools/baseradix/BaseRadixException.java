package com.devtools.baseradix;

public class BaseRadixException extends RuntimeException {

    private final String errorCode;

    public BaseRadixException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public BaseRadixException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
