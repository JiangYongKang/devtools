package com.devtools.auditlog;

public class AuditLogException extends RuntimeException {

    private final String errorCode;
    private final String errorMessage;
    private final Long actualSize;
    private final Long maxSize;
    private final String missingField;
    private final Integer actualDepth;
    private final Integer maxDepth;

    public AuditLogException(String errorCode, String errorMessage) {
        super(errorMessage);
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.actualSize = null;
        this.maxSize = null;
        this.missingField = null;
        this.actualDepth = null;
        this.maxDepth = null;
    }

    public AuditLogException(String errorCode, String errorMessage, Long actualSize, Long maxSize) {
        super(errorMessage);
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.actualSize = actualSize;
        this.maxSize = maxSize;
        this.missingField = null;
        this.actualDepth = null;
        this.maxDepth = null;
    }

    public AuditLogException(String errorCode, String errorMessage, String missingField) {
        super(errorMessage);
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.actualSize = null;
        this.maxSize = null;
        this.missingField = missingField;
        this.actualDepth = null;
        this.maxDepth = null;
    }

    public AuditLogException(String errorCode, String errorMessage, Integer actualDepth, Integer maxDepth) {
        super(errorMessage);
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.actualSize = null;
        this.maxSize = null;
        this.missingField = null;
        this.actualDepth = actualDepth;
        this.maxDepth = maxDepth;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public Long getActualSize() {
        return actualSize;
    }

    public Long getMaxSize() {
        return maxSize;
    }

    public String getMissingField() {
        return missingField;
    }

    public Integer getActualDepth() {
        return actualDepth;
    }

    public Integer getMaxDepth() {
        return maxDepth;
    }
}
