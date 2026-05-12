package com.devtools.pathnorm;

public class PathNormException extends RuntimeException {

    private final String errorCode;
    private final String component;

    public PathNormException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.component = null;
    }

    public PathNormException(String errorCode, String message, String component) {
        super(message);
        this.errorCode = errorCode;
        this.component = component;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getComponent() {
        return component;
    }
}
