package com.devtools.tiercache;

public class TierCacheException extends RuntimeException {

    private final String errorCode;

    public TierCacheException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
