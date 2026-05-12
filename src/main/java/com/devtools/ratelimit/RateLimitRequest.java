package com.devtools.ratelimit;

public record RateLimitRequest(
        String identifier,
        RateLimitAlgorithm algorithm,
        Long windowSizeSeconds,
        Long limitPerWindow,
        Long burstCapacity,
        Long requestCount
) {}
