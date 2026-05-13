package com.devtools.schedidem;

public class SchedIdemException extends RuntimeException {

    private final String errorCode;

    public SchedIdemException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public SchedIdemException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
