package com.devtools.changelogtpl;

public class ChangelogTemplateException extends RuntimeException {

    private final String errorCode;
    private final String placeholderName;
    private final Long actualSize;
    private final Long maxSize;

    public ChangelogTemplateException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.placeholderName = null;
        this.actualSize = null;
        this.maxSize = null;
    }

    public ChangelogTemplateException(String errorCode, String message, String placeholderName) {
        super(message);
        this.errorCode = errorCode;
        this.placeholderName = placeholderName;
        this.actualSize = null;
        this.maxSize = null;
    }

    public ChangelogTemplateException(String errorCode, String message, Long actualSize, Long maxSize) {
        super(message);
        this.errorCode = errorCode;
        this.placeholderName = null;
        this.actualSize = actualSize;
        this.maxSize = maxSize;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getPlaceholderName() {
        return placeholderName;
    }

    public Long getActualSize() {
        return actualSize;
    }

    public Long getMaxSize() {
        return maxSize;
    }
}
