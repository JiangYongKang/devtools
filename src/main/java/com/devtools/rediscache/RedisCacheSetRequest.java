package com.devtools.rediscache;

public record RedisCacheSetRequest(
        String key,
        String value,
        Long ttlSeconds,
        Boolean setNx
) {

    public long effectiveTtlSeconds() {
        return ttlSeconds != null ? ttlSeconds : RedisCacheConfiguration.DEFAULT_TTL_SECONDS;
    }

    public boolean effectiveSetNx() {
        return setNx != null ? setNx : false;
    }

    public static RedisCacheSetRequest of(String key, String value) {
        return new RedisCacheSetRequest(key, value, null, null);
    }

    public static RedisCacheSetRequest of(String key, String value, long ttlSeconds) {
        return new RedisCacheSetRequest(key, value, ttlSeconds, null);
    }

    public static RedisCacheSetRequest setNx(String key, String value, long ttlSeconds) {
        return new RedisCacheSetRequest(key, value, ttlSeconds, true);
    }
}
