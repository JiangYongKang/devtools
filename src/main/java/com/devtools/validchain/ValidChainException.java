package com.devtools.validchain;

public class ValidChainException extends RuntimeException {

    private final String errorCode;

    public ValidChainException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public ValidChainException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
