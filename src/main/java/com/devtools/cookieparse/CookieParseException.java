package com.devtools.cookieparse;

public class CookieParseException extends RuntimeException {
    private final CookieParseErrorCode errorCode;
    private final int failedIndex;
    private final String detail;

    public CookieParseException(CookieParseErrorCode errorCode, int failedIndex, String detail) {
        super(detail);
        this.errorCode = errorCode;
        this.failedIndex = failedIndex;
        this.detail = detail;
    }

    public CookieParseErrorCode getErrorCode() {
        return errorCode;
    }

    public int getFailedIndex() {
        return failedIndex;
    }

    public String getDetail() {
        return detail;
    }
}
