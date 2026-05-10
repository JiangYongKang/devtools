package com.devtools.regex;

public class RegexToolException extends RuntimeException {

    private final String errorCode;
    private final String pattern;
    private final Integer nearPosition;

    public RegexToolException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.pattern = null;
        this.nearPosition = null;
    }

    public RegexToolException(String errorCode, String message, String pattern) {
        super(message);
        this.errorCode = errorCode;
        this.pattern = pattern;
        this.nearPosition = null;
    }

    public RegexToolException(String errorCode, String message, String pattern, Integer nearPosition) {
        super(message);
        this.errorCode = errorCode;
        this.pattern = pattern;
        this.nearPosition = nearPosition;
    }

    public RegexToolException(String errorCode, String message, String pattern, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.pattern = pattern;
        this.nearPosition = null;
    }

    public RegexToolException(String errorCode, String message, String pattern, Integer nearPosition, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.pattern = pattern;
        this.nearPosition = nearPosition;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getPattern() {
        return pattern;
    }

    public Integer getNearPosition() {
        return nearPosition;
    }
}
