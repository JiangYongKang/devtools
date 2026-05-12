package com.devtools.unitconv;

public class UnitConvException extends RuntimeException {

    private final String errorCode;

    public UnitConvException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
