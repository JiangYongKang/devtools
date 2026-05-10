package com.devtools.base64;

public class Base64Exception extends RuntimeException {
    private final String errorCode;

    public Base64Exception(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public Base64Exception(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
