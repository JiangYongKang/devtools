package com.devtools.auditlog;

public record AuditLogResult(
        String serializedJson,
        int fieldCount,
        long outputBytes,
        String templateName,
        String templateVersion
) {
}
