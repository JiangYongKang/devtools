package com.devtools.rediscache;

public record RedisCacheExistsResult(
        String key,
        boolean exists
) {
}
