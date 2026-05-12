package com.devtools.distlock.redis;

public final class LockScripts {

    public static final String ACQUIRE =
            "local token = redis.call('GET', KEYS[1]) " +
            "if token == false then " +
            "  redis.call('SET', KEYS[1], ARGV[1], 'EX', ARGV[2]) " +
            "  redis.call('HSET', KEYS[1] .. ':meta', 'renew_count', '0', 'token', ARGV[1]) " +
            "  redis.call('EXPIRE', KEYS[1] .. ':meta', ARGV[2]) " +
            "  return 1 " +
            "elseif token == ARGV[1] then " +
            "  return 0 " +
            "else " +
            "  return -1 " +
            "end";

    public static final String RELEASE =
            "local token = redis.call('GET', KEYS[1]) " +
            "if token == false then " +
            "  return -2 " +
            "elseif token == ARGV[1] then " +
            "  redis.call('DEL', KEYS[1]) " +
            "  redis.call('DEL', KEYS[1] .. ':meta') " +
            "  return 1 " +
            "else " +
            "  return -1 " +
            "end";

    public static final String RENEW =
            "local token = redis.call('GET', KEYS[1]) " +
            "if token == false then " +
            "  return -2 " +
            "elseif token ~= ARGV[1] then " +
            "  return -1 " +
            "end " +
            "local metaKey = KEYS[1] .. ':meta' " +
            "local renewCount = tonumber(redis.call('HGET', metaKey, 'renew_count') or '0') " +
            "local maxRenewCount = tonumber(ARGV[3]) " +
            "if renewCount >= maxRenewCount then " +
            "  return -3 " +
            "end " +
            "local newRenewCount = renewCount + 1 " +
            "redis.call('EXPIRE', KEYS[1], ARGV[2]) " +
            "redis.call('HSET', metaKey, 'renew_count', tostring(newRenewCount)) " +
            "redis.call('EXPIRE', metaKey, ARGV[2]) " +
            "return newRenewCount";

    private LockScripts() {
    }
}
