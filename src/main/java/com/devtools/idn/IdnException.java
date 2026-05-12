package com.devtools.idn;

public class IdnException extends RuntimeException {

    private final String errorCode;
    private final String component;

    public IdnException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.component = null;
    }

    public IdnException(String errorCode, String message, String component) {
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
