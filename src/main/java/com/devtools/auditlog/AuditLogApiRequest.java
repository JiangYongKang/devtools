package com.devtools.auditlog;

import java.util.Map;

public record AuditLogApiRequest(
        String templateName,
        String templateVersion,
        String eventId,
        Long timestampMillis,
        Map<String, Object> payload
) {
}
