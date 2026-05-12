package com.devtools.distlock.redis;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.stereotype.Component;

@Component
public class StubRedisClient implements RedisClient {

    private final ConcurrentHashMap<String, String> data = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> ttlMap = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, ConcurrentHashMap<String, String>> metaMap = new ConcurrentHashMap<>();
    private final AtomicBoolean connected = new AtomicBoolean(true);

    @Override
    public ScriptResult evalAcquire(String key, String token, int ttlSeconds) {
        String existing = data.get(key);
        if (existing == null) {
            data.put(key, token);
            ttlMap.put(key, (long) ttlSeconds);
            ConcurrentHashMap<String, String> meta = new ConcurrentHashMap<>();
            meta.put("renew_count", "0");
            meta.put("token", token);
            metaMap.put(key, meta);
            return ScriptResult.success(1L);
        } else if (existing.equals(token)) {
            return ScriptResult.success(0L);
        } else {
            return ScriptResult.failure("KEY_HELD_BY_OTHER");
        }
    }

    @Override
    public ScriptResult evalRelease(String key, String token) {
        String existing = data.get(key);
        if (existing == null) {
            return ScriptResult.failure("LOCK_NOT_EXIST");
        } else if (existing.equals(token)) {
            data.remove(key);
            ttlMap.remove(key);
            metaMap.remove(key);
            return ScriptResult.success(1L);
        } else {
            return ScriptResult.failure("WRONG_TOKEN");
        }
    }

    @Override
    public ScriptResult evalRenew(String key, String token, int ttlSeconds, int maxRenewCount) {
        String existing = data.get(key);
        if (existing == null) {
            return ScriptResult.failure("LOCK_NOT_EXIST");
        }
        if (!existing.equals(token)) {
            return ScriptResult.failure("WRONG_TOKEN");
        }
        ConcurrentHashMap<String, String> meta = metaMap.get(key);
        if (meta == null) {
            return ScriptResult.failure("LOCK_NOT_EXIST");
        }
        int renewCount = Integer.parseInt(meta.getOrDefault("renew_count", "0"));
        if (renewCount >= maxRenewCount) {
            return ScriptResult.failure("MAX_RENEW_EXCEEDED");
        }
        int newRenewCount = renewCount + 1;
        ttlMap.put(key, (long) ttlSeconds);
        meta.put("renew_count", String.valueOf(newRenewCount));
        return ScriptResult.success((long) newRenewCount);
    }

    @Override
    public Long ttl(String key) {
        return ttlMap.get(key);
    }

    @Override
    public boolean isConnected() {
        return connected.get();
    }

    public void setConnected(boolean connected) {
        this.connected.set(connected);
    }

    public void clear() {
        data.clear();
        ttlMap.clear();
        metaMap.clear();
        connected.set(true);
    }

    public void expireKey(String key) {
        data.remove(key);
        ttlMap.remove(key);
        metaMap.remove(key);
    }

    public int getRenewCount(String key) {
        ConcurrentHashMap<String, String> meta = metaMap.get(key);
        if (meta == null) return 0;
        return Integer.parseInt(meta.getOrDefault("renew_count", "0"));
    }
}
