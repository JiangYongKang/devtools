package com.devtools.tiercache;

public record TierCacheStats(
        String namespace,
        int totalLevels,
        long totalCapacity,
        CapacityPolicy capacityPolicy,
        long totalEntries,
        long totalEstimatedBytes,
        long hitCount,
        long missCount,
        long evictionCount,
        long expirationCount
) {}
