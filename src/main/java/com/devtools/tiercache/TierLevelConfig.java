package com.devtools.tiercache;

public record TierLevelConfig(
        long ttlMillis,
        long capacity
) {}
