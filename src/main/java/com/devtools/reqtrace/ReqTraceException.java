package com.devtools.reqtrace;

public class ReqTraceException extends RuntimeException {

    private final String errorCode;

    public ReqTraceException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
