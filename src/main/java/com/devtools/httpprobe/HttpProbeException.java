package com.devtools.httpprobe;

public class HttpProbeException extends RuntimeException {

    private final String errorCode;

    public HttpProbeException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public HttpProbeException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
