package com.devtools.cfgsnaprollback;

public class CfgSnapRollbackException extends RuntimeException {
    private final String errorCode;

    public CfgSnapRollbackException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public CfgSnapRollbackException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
