package com.devtools.strmetrics;

public class StringMetricsException extends RuntimeException {

    private final String errorCode;
    private final String snippet;

    public StringMetricsException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.snippet = "";
    }

    public StringMetricsException(String errorCode, String message, String snippet) {
        super(message);
        this.errorCode = errorCode;
        this.snippet = snippet;
    }

    public StringMetricsException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.snippet = "";
    }

    public StringMetricsException(String errorCode, String message, String snippet, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.snippet = snippet;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getSnippet() {
        return snippet;
    }
}
