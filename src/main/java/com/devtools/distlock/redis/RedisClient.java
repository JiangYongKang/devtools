package com.devtools.distlock.redis;

public interface RedisClient {

    ScriptResult evalAcquire(String key, String token, int ttlSeconds);

    ScriptResult evalRelease(String key, String token);

    ScriptResult evalRenew(String key, String token, int ttlSeconds, int maxRenewCount);

    Long ttl(String key);

    boolean isConnected();
}
