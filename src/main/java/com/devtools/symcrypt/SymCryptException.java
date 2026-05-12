package com.devtools.symcrypt;

public class SymCryptException extends RuntimeException {

    private final String errorCode;

    public SymCryptException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public SymCryptException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
