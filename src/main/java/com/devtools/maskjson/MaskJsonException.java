package com.devtools.maskjson;

public class MaskJsonException extends RuntimeException {

    private final String errorCode;
    private final Long actualSize;
    private final Long maxSize;
    private final Integer actualDepth;
    private final Integer maxDepth;
    private final String conflictingKey;
    private final String firstRule;
    private final String secondRule;

    public MaskJsonException(String errorCode, String errorMessage) {
        super(errorMessage);
        this.errorCode = errorCode;
        this.actualSize = null;
        this.maxSize = null;
        this.actualDepth = null;
        this.maxDepth = null;
        this.conflictingKey = null;
        this.firstRule = null;
        this.secondRule = null;
    }

    public MaskJsonException(String errorCode, String errorMessage, Long actualSize, Long maxSize) {
        super(errorMessage);
        this.errorCode = errorCode;
        this.actualSize = actualSize;
        this.maxSize = maxSize;
        this.actualDepth = null;
        this.maxDepth = null;
        this.conflictingKey = null;
        this.firstRule = null;
        this.secondRule = null;
    }

    public MaskJsonException(String errorCode, String errorMessage, Integer actualDepth, Integer maxDepth) {
        super(errorMessage);
        this.errorCode = errorCode;
        this.actualSize = null;
        this.maxSize = null;
        this.actualDepth = actualDepth;
        this.maxDepth = maxDepth;
        this.conflictingKey = null;
        this.firstRule = null;
        this.secondRule = null;
    }

    public MaskJsonException(String errorCode, String errorMessage, String conflictingKey, String firstRule, String secondRule) {
        super(errorMessage);
        this.errorCode = errorCode;
        this.actualSize = null;
        this.maxSize = null;
        this.actualDepth = null;
        this.maxDepth = null;
        this.conflictingKey = conflictingKey;
        this.firstRule = firstRule;
        this.secondRule = secondRule;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public Long getActualSize() {
        return actualSize;
    }

    public Long getMaxSize() {
        return maxSize;
    }

    public Integer getActualDepth() {
        return actualDepth;
    }

    public Integer getMaxDepth() {
        return maxDepth;
    }

    public String getConflictingKey() {
        return conflictingKey;
    }

    public String getFirstRule() {
        return firstRule;
    }

    public String getSecondRule() {
        return secondRule;
    }
}
