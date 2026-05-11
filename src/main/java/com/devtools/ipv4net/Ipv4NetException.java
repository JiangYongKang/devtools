package com.devtools.ipv4net;

public class Ipv4NetException extends RuntimeException {

    private final String errorCode;

    public Ipv4NetException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public Ipv4NetException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
