package com.devtools.rediscache;

public record RedisCacheDeleteResult(
        String key,
        boolean deleted
) {
}
