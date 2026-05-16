package com.devtools.depcmatrix;

public class DepcMatrixException extends RuntimeException {

    private final String errorCode;

    public DepcMatrixException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public DepcMatrixException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
