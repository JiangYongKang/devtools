package com.devtools.shortlink;

public class ShortLinkException extends RuntimeException {

    private final String errorCode;
    private final String errorDetail;
    private final Integer retryAttempts;

    public ShortLinkException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.errorDetail = null;
        this.retryAttempts = null;
    }

    public ShortLinkException(String errorCode, String message, String errorDetail) {
        super(message);
        this.errorCode = errorCode;
        this.errorDetail = errorDetail;
        this.retryAttempts = null;
    }

    public ShortLinkException(String errorCode, String message, String errorDetail, Integer retryAttempts) {
        super(message);
        this.errorCode = errorCode;
        this.errorDetail = errorDetail;
        this.retryAttempts = retryAttempts;
    }

    public ShortLinkException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.errorDetail = null;
        this.retryAttempts = null;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getErrorDetail() {
        return errorDetail;
    }

    public Integer getRetryAttempts() {
        return retryAttempts;
    }
}
