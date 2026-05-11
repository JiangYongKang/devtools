package com.devtools.color;

public class ColorException extends RuntimeException {

    private final String errorCode;

    public ColorException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public ColorException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
