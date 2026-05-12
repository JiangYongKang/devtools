package com.devtools.idemkey;

public class IdemKeyException extends RuntimeException {

    private final String errorCode;

    public IdemKeyException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
