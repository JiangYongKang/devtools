package com.devtools.distlock;

public record LockAcquireResult(
        boolean acquired,
        String key,
        String token,
        int ttlSeconds,
        Integer renewCount,
        Long remainingTtlSeconds
) {
}
