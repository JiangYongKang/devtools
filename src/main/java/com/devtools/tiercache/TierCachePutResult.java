package com.devtools.tiercache;

public record TierCachePutResult(
        boolean success,
        long evictedEntries
) {}
