package com.devtools.tiercache;

public record TierCacheApiLevelConfig(
        long ttlMillis,
        long capacity
) {}
