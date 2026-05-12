package com.devtools.lorem;

public class LoremException extends RuntimeException {

    private final String errorCode;

    public LoremException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public LoremException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
