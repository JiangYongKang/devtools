package com.devtools.rediscache;

import java.util.Map;

public record RedisCacheBatchGetResult(
        Map<String, String> entries
) {
}
