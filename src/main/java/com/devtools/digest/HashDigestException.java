package com.devtools.digest;

public class HashDigestException extends RuntimeException {

    private final String errorCode;

    public HashDigestException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public HashDigestException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
