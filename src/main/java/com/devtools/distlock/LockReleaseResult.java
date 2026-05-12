package com.devtools.distlock;

public record LockReleaseResult(
        boolean released,
        String key,
        String failureReason
) {
}
