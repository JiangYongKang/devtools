package com.devtools.distlock;

public record LockRenewResult(
        boolean renewed,
        String key,
        String token,
        int renewCount,
        int remainingTtlSeconds,
        String failureReason
) {
}
