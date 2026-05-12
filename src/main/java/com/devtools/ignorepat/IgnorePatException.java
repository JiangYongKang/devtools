package com.devtools.ignorepat;

public class IgnorePatException extends RuntimeException {
    private final String errorCode;
    private final String snippet;
    private final Integer patternIndex;

    public IgnorePatException(String errorCode, String message, String snippet) {
        super(message);
        this.errorCode = errorCode;
        this.snippet = snippet;
        this.patternIndex = null;
    }

    public IgnorePatException(String errorCode, String message, String snippet, Integer patternIndex) {
        super(message);
        this.errorCode = errorCode;
        this.snippet = snippet;
        this.patternIndex = patternIndex;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getSnippet() {
        return snippet;
    }

    public Integer getPatternIndex() {
        return patternIndex;
    }
}
