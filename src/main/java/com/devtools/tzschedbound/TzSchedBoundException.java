package com.devtools.tzschedbound;

public class TzSchedBoundException extends RuntimeException {

    private final String errorCode;

    public TzSchedBoundException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public TzSchedBoundException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
