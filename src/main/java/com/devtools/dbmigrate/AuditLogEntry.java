package com.devtools.dbmigrate;

import java.time.Instant;
import java.util.List;

public record AuditLogEntry(
        long sequence,
        String operation,
        String batchId,
        List<String> relativePaths,
        String operator,
        Instant timestamp,
        boolean success,
        String errorCode,
        String errorMessage
) {
}
