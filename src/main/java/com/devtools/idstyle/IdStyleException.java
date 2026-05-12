package com.devtools.idstyle;

public class IdStyleException extends RuntimeException {

    private final String errorCode;

    public IdStyleException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
