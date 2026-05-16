package com.devtools.cfgsnaprollback;

import java.time.Instant;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

public record CfgSnapshot(
        String snapshotId,
        int formatVersion,
        String label,
        String contentDigest,
        Map<String, String> entries,
        Instant createdAt,
        boolean valid
) {
    public static final int FORMAT_VERSION = 1;
    public static final int MAX_ENTRIES = 1000;
    public static final int MAX_VALUE_BYTES = 4096;

    public CfgSnapshot {
        Objects.requireNonNull(snapshotId, "snapshotId must not be null");
        Objects.requireNonNull(entries, "entries must not be null");
        
        Map<String, String> sortedEntries = new TreeMap<>(entries);
        entries = Collections.unmodifiableMap(sortedEntries);
    }

    public CfgSnapshot(String snapshotId, String label, Map<String, String> entries, String contentDigest) {
        this(snapshotId, FORMAT_VERSION, label, contentDigest, entries, Instant.now(), true);
    }

    public int entryCount() {
        return entries.size();
    }

    public int calculateTotalValueBytes() {
        return entries.values().stream()
                .mapToInt(v -> v != null ? v.getBytes().length : 0)
                .sum();
    }
}
