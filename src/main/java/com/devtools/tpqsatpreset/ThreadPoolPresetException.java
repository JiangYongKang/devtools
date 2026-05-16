package com.devtools.tpqsatpreset;

public class ThreadPoolPresetException extends RuntimeException {

    private final String errorCode;

    public ThreadPoolPresetException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
