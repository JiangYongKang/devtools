package com.devtools.rediscache;

import java.util.List;

public record RedisCacheBatchSetRequest(
        List<Entry> entries,
        Long ttlSeconds
) {

    public record Entry(
            String key,
            String value
    ) {
    }

    public long effectiveTtlSeconds() {
        return ttlSeconds != null ? ttlSeconds : RedisCacheConfiguration.DEFAULT_TTL_SECONDS;
    }

    public static RedisCacheBatchSetRequest of(List<Entry> entries) {
        return new RedisCacheBatchSetRequest(entries, null);
    }

    public static RedisCacheBatchSetRequest of(List<Entry> entries, long ttlSeconds) {
        return new RedisCacheBatchSetRequest(entries, ttlSeconds);
    }
}
