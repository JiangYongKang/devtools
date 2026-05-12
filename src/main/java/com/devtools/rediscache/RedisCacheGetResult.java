package com.devtools.rediscache;

public record RedisCacheGetResult(
        String key,
        String value,
        boolean exists
) {
}
