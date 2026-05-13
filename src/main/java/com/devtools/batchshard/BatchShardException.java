package com.devtools.batchshard;

public class BatchShardException extends RuntimeException {

    private final String errorCode;
    private final Integer maxAllowed;

    public BatchShardException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.maxAllowed = null;
    }

    public BatchShardException(String errorCode, String message, Integer maxAllowed) {
        super(message);
        this.errorCode = errorCode;
        this.maxAllowed = maxAllowed;
    }

    public BatchShardException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.maxAllowed = null;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public Integer getMaxAllowed() {
        return maxAllowed;
    }
}
