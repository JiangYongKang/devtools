package com.devtools.rediscache;

public record RedisCacheSetResult(
        String key,
        boolean success,
        long ttlSeconds
) {
}
