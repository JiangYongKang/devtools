package com.devtools.distlock.api;

public record DistLockApiRequest(
        String key,
        String token,
        Integer ttlSeconds
) {
}
