package com.devtools.rediscache;

import java.util.List;

public record RedisCacheBatchDeleteRequest(
        List<String> keys
) {

    public static RedisCacheBatchDeleteRequest of(List<String> keys) {
        return new RedisCacheBatchDeleteRequest(keys);
    }
}
