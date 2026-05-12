package com.devtools.sensword;

public class SensWordException extends RuntimeException {

    private final String errorCode;

    public SensWordException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public SensWordException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
