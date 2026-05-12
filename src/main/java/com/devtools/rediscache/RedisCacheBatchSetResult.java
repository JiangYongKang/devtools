package com.devtools.rediscache;

import java.util.List;

public record RedisCacheBatchSetResult(
        List<String> keys,
        boolean success,
        long ttlSeconds
) {
}
