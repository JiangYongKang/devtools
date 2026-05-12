package com.devtools.rediscache;

public record RedisCacheDeleteRequest(
        String key
) {

    public static RedisCacheDeleteRequest of(String key) {
        return new RedisCacheDeleteRequest(key);
    }
}
