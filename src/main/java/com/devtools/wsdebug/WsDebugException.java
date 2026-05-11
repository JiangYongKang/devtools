package com.devtools.wsdebug;

public class WsDebugException extends RuntimeException {

    private final String errorCode;

    public WsDebugException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public WsDebugException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
