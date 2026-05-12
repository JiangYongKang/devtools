package com.devtools.rediscache;

public record RedisCacheExistsRequest(
        String key
) {

    public static RedisCacheExistsRequest of(String key) {
        return new RedisCacheExistsRequest(key);
    }
}
