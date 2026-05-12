package com.devtools.rediscache;

import java.util.List;

public record RedisCacheBatchGetRequest(
        List<String> keys
) {

    public static RedisCacheBatchGetRequest of(List<String> keys) {
        return new RedisCacheBatchGetRequest(keys);
    }
}
