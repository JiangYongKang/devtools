package com.devtools.logringbuffer.api;

import java.util.List;

public record LogRingBufferApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage,
        Long maxAllowed
) {
    public static <T> LogRingBufferApiResponse<T> success(T data) {
        return new LogRingBufferApiResponse<>(true, data, null, null, null);
    }

    public static <T> LogRingBufferApiResponse<T> error(String errorCode, String errorMessage) {
        return new LogRingBufferApiResponse<>(false, null, errorCode, errorMessage, null);
    }

    public static <T> LogRingBufferApiResponse<T> errorWithLimit(
            String errorCode,
            String errorMessage,
            Long maxAllowed
    ) {
        return new LogRingBufferApiResponse<>(false, null, errorCode, errorMessage, maxAllowed);
    }

    public record WriteResultView(
            boolean accepted,
            boolean dropped,
            boolean merged,
            boolean timedOut,
            long acceptedCount,
            long droppedCount,
            long mergedCount,
            long overwrittenCount
    ) {
    }

    public record SnapshotView(
            List<LogEntryView> entries,
            String consistencyLevel,
            boolean truncated,
            int truncatedCount,
            long snapshotId,
            long generationTimestampMs
    ) {
    }

    public record LogEntryView(
            String level,
            String message,
            String fingerprint,
            String timestamp,
            long mergeCount
    ) {
    }

    public record MetricsView(
            int capacity,
            int currentSize,
            long totalWritten,
            long totalAccepted,
            long totalDropped,
            long totalMerged,
            long totalOverwritten,
            int fingerprintBuckets,
            int timeBuckets,
            long lastGenerationTimestampMs,
            int clockRewindCount
    ) {
    }
}
