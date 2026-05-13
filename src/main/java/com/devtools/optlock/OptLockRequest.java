package com.devtools.optlock;

import java.util.Map;

public record OptLockRequest(
        String entityKey,
        Object expectVersion,
        Object newVersion,
        Map<String, Object> entityPayload
) {
}
