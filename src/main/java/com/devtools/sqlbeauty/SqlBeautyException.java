package com.devtools.sqlbeauty;

public class SqlBeautyException extends RuntimeException {

    private final String errorCode;
    private final String offendingInput;

    public SqlBeautyException(String errorCode, String message, String offendingInput) {
        super(message);
        this.errorCode = errorCode;
        this.offendingInput = offendingInput;
    }

    public SqlBeautyException(String errorCode, String message, String offendingInput, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.offendingInput = offendingInput;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getOffendingInput() {
        return offendingInput;
    }
}
