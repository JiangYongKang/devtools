package com.devtools.maskjson;

public class MaskJsonException extends RuntimeException {
    private final String errorCode;

    public MaskJsonException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public MaskJsonException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
