package com.devtools.featflag;

public class FeatFlagException extends RuntimeException {

    private final String errorCode;

    public FeatFlagException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public FeatFlagException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
