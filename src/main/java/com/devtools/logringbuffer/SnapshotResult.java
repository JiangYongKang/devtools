package com.devtools.logringbuffer;

import java.util.List;

public record SnapshotResult(
        List<LogEntry> entries,
        ConsistencyLevel consistencyLevel,
        boolean truncated,
        int truncatedCount,
        long snapshotId,
        long generationTimestampMs
) {
    public static SnapshotResult empty(ConsistencyLevel level, long generationTimestampMs) {
        return new SnapshotResult(List.of(), level, false, 0, 0, generationTimestampMs);
    }
}
