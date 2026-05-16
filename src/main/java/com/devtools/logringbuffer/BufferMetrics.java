package com.devtools.logringbuffer;

public record BufferMetrics(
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
    public static BufferMetrics empty(int capacity) {
        return new BufferMetrics(capacity, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
    }
}
