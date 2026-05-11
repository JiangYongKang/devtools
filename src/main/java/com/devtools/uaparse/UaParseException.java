package com.devtools.uaparse;

public class UaParseException extends RuntimeException {

    private final String errorCode;

    public UaParseException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public UaParseException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
