package com.devtools.service.timestamp;

public class TimestampConversionException extends RuntimeException {
    private final String errorCode;

    public TimestampConversionException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public TimestampConversionException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
