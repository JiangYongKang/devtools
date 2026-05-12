package com.devtools.auditlog;

public record AuditLogApiErrorResponse(
        boolean success,
        String errorCode,
        String errorMessage,
        Long actualSize,
        Long maxSize,
        String missingField,
        Integer actualDepth,
        Integer maxDepth,
        String version
) {

    public static AuditLogApiErrorResponse create(String errorCode, String errorMessage) {
        return new AuditLogApiErrorResponse(
                false,
                errorCode,
                errorMessage,
                null,
                null,
                null,
                null,
                null,
                "1.0.0"
        );
    }

    public static AuditLogApiErrorResponse create(AuditLogException e) {
        return new AuditLogApiErrorResponse(
                false,
                e.getErrorCode(),
                e.getErrorMessage(),
                e.getActualSize(),
                e.getMaxSize(),
                e.getMissingField(),
                e.getActualDepth(),
                e.getMaxDepth(),
                "1.0.0"
        );
    }
}
