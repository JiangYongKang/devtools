package com.devtools.hextext;

public class HexTextException extends RuntimeException {

    private final String errorCode;

    public HexTextException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public HexTextException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
