package com.devtools.logringbuffer.api;

import java.util.List;

public record LogRingBufferApiRequest(
        String level,
        String message,
        String fingerprint,
        String writeMode,
        Long timeoutMs,
        String consistencyLevel,
        List<LogEntryItem> entries
) {
    public record LogEntryItem(
            String level,
            String message,
            String fingerprint
    ) {
        public LogEntryItem {
            if (level == null || level.isBlank()) {
                throw new IllegalArgumentException("level is required");
            }
            if (message == null || message.isBlank()) {
                throw new IllegalArgumentException("message is required");
            }
        }
    }

    public LogRingBufferApiRequest {
        if (entries != null && !entries.isEmpty()) {
            for (LogEntryItem item : entries) {
                if (item == null) {
                    throw new IllegalArgumentException("entry cannot be null");
                }
            }
        }
    }
}
