package com.devtools.distlock;

public record LockRenewRequest(
        String key,
        String token
) {
}
