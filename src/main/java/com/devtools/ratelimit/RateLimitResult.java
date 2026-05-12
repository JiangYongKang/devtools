package com.devtools.ratelimit;

public record RateLimitResult(
        String identifier,
        boolean allowed,
        long remainingLimit,
        long windowSizeSeconds,
        long limitPerWindow,
        long usedInWindow,
        long burstRemaining
) {}
