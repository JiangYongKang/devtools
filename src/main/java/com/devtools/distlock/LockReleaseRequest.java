package com.devtools.distlock;

public record LockReleaseRequest(
        String key,
        String token
) {
}
