package com.devtools.service.url;

public class UrlEncodeDecodeException extends RuntimeException {
    private final String errorCode;

    public UrlEncodeDecodeException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public UrlEncodeDecodeException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
