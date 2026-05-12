package com.devtools.rediscache;

import java.util.List;

public record RedisCacheBatchDeleteResult(
        List<String> keys,
        long deletedCount
) {
}
