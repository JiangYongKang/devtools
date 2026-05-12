package com.devtools.auditlog;

import java.util.List;

public record AuditLogTemplate(
        String templateName,
        String templateVersion,
        String eventType,
        List<AuditFieldConfig> fields,
        int maxFieldCount,
        int maxNestedDepth,
        long maxOutputBytes
) {
}
