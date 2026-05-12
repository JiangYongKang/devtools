package com.devtools.auditlog;

public record AuditLogApiSuccessResponse(
        boolean success,
        String serializedJson,
        int fieldCount,
        long outputBytes,
        String templateName,
        String templateVersion,
        String version
) {

    public static AuditLogApiSuccessResponse create(AuditLogResult result) {
        return new AuditLogApiSuccessResponse(
                true,
                result.serializedJson(),
                result.fieldCount(),
                result.outputBytes(),
                result.templateName(),
                result.templateVersion(),
                "1.0.0"
        );
    }
}
