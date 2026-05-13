package com.devtools.msgidem;

public class MsgIdemException extends RuntimeException {

    private final String errorCode;

    public MsgIdemException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public MsgIdemException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
