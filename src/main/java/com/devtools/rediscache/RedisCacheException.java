package com.devtools.rediscache;

public class RedisCacheException extends RuntimeException {

    private final String errorCode;
    private final String component;

    public RedisCacheException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.component = null;
    }

    public RedisCacheException(String errorCode, String message, String component) {
        super(message);
        this.errorCode = errorCode;
        this.component = component;
    }

    public RedisCacheException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.component = null;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getComponent() {
        return component;
    }
}
