package com.devtools.pemview;

public class PemViewException extends RuntimeException {

    private final String errorCode;

    public PemViewException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public PemViewException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
