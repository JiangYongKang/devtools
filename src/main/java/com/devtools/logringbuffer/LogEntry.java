package com.devtools.logringbuffer;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

public record LogEntry(
        LogLevel level,
        String message,
        String fingerprint,
        Instant timestamp,
        long mergeCount
) {
    public static final long INITIAL_MERGE_COUNT = 1L;

    public LogEntry {
        if (level == null) {
            throw new LogRingBufferException("NULL_INPUT", "level cannot be null");
        }
        if (message == null) {
            throw new LogRingBufferException("NULL_INPUT", "message cannot be null");
        }
        if (message.isEmpty()) {
            throw new LogRingBufferException("ILLEGAL_LOG_LINE", "message cannot be empty");
        }
        if (timestamp == null) {
            timestamp = Instant.now();
        }
        if (mergeCount <= 0) {
            mergeCount = INITIAL_MERGE_COUNT;
        }
    }

    public static LogEntry of(LogLevel level, String message) {
        return new LogEntry(level, message, null, Instant.now(), INITIAL_MERGE_COUNT);
    }

    public static LogEntry of(LogLevel level, String message, String fingerprint) {
        return new LogEntry(level, message, fingerprint, Instant.now(), INITIAL_MERGE_COUNT);
    }

    public int messageByteSize() {
        return message.getBytes(StandardCharsets.UTF_8).length;
    }

    public LogEntry mergedWith(LogEntry other) {
        if (other == null) {
            return this;
        }
        return new LogEntry(
                this.level,
                this.message,
                this.fingerprint,
                this.timestamp.isBefore(other.timestamp) ? this.timestamp : other.timestamp,
                this.mergeCount + other.mergeCount
        );
    }

    public String effectiveFingerprint() {
        if (fingerprint != null && !fingerprint.isEmpty()) {
            return fingerprint;
        }
        return level.name() + "|" + message;
    }
}
