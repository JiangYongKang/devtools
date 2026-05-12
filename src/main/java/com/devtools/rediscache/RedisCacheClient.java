package com.devtools.rediscache;

import java.util.List;
import java.util.Map;

public interface RedisCacheClient {

    String get(String key);

    Map<String, String> mget(List<String> keys);

    boolean set(String key, String value);

    boolean set(String key, String value, long ttlSeconds);

    boolean setNx(String key, String value, long ttlSeconds);

    boolean mset(Map<String, String> entries);

    boolean delete(String key);

    long delete(List<String> keys);

    boolean exists(String key);

    long ttl(String key);

    boolean expire(String key, long ttlSeconds);
}
