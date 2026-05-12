package com.devtools.distlock;

public record LockAcquireRequest(
        String key,
        Integer ttlSeconds
) {
}
