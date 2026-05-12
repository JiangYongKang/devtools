package com.devtools.rediscache;

public record RedisCacheGetRequest(
        String key,
        Boolean checkExists
) {

    public boolean effectiveCheckExists() {
        return checkExists != null ? checkExists : false;
    }

    public static RedisCacheGetRequest of(String key) {
        return new RedisCacheGetRequest(key, null);
    }

    public static RedisCacheGetRequest of(String key, boolean checkExists) {
        return new RedisCacheGetRequest(key, checkExists);
    }
}
