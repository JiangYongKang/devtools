package com.devtools.restmock;

public class RestMockException extends RuntimeException {
    private final String errorCode;
    private final String snippet;
    private final Integer ruleIndex;
    private final String field;

    public RestMockException(String errorCode, String message) {
        this(errorCode, message, null, null, null);
    }

    public RestMockException(String errorCode, String message, String snippet, Integer ruleIndex) {
        this(errorCode, message, snippet, ruleIndex, null);
    }

    public RestMockException(String errorCode, String message, String snippet, Integer ruleIndex, String field) {
        super(message);
        this.errorCode = errorCode;
        this.snippet = snippet;
        this.ruleIndex = ruleIndex;
        this.field = field;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getSnippet() {
        return snippet;
    }

    public Integer getRuleIndex() {
        return ruleIndex;
    }

    public String getField() {
        return field;
    }
}
