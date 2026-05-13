package com.devtools.cfghot;

public class CfgHotException extends RuntimeException {

    private final String errorCode;

    public CfgHotException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public CfgHotException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
