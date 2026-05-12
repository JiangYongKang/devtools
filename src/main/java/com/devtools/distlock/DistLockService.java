package com.devtools.distlock;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.devtools.distlock.redis.RedisClient;
import com.devtools.distlock.redis.ScriptResult;

@Service
public class DistLockService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_KEY_TOO_LONG = "KEY_TOO_LONG";
    private static final String ERROR_CODE_INVALID_TTL = "INVALID_TTL";
    private static final String ERROR_CODE_EMPTY_TOKEN = "EMPTY_TOKEN";
    private static final String ERROR_CODE_LOCK_HELD = "LOCK_HELD";
    private static final String ERROR_CODE_WRONG_TOKEN = "WRONG_TOKEN";
    private static final String ERROR_CODE_LOCK_NOT_EXIST = "LOCK_NOT_EXIST";
    private static final String ERROR_CODE_MAX_RENEW_EXCEEDED = "MAX_RENEW_EXCEEDED";
    private static final String ERROR_CODE_REDIS_FAILURE = "REDIS_FAILURE";

    private final RedisClient redisClient;
    private final ScheduledExecutorService watchdogExecutor;
    private final ConcurrentHashMap<String, WatchdogContext> activeWatchdogs;
    private final SecureRandom secureRandom;

    @Autowired
    public DistLockService(RedisClient redisClient) {
        this.redisClient = redisClient;
        this.watchdogExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "distlock-watchdog");
            t.setDaemon(true);
            return t;
        });
        this.activeWatchdogs = new ConcurrentHashMap<>();
        this.secureRandom = new SecureRandom();
    }

    public LockAcquireResult acquire(LockAcquireRequest request) {
        validateAcquireRequest(request);

        LockKey lockKey = new LockKey(request.key());
        int ttlSeconds = resolveTtl(request.ttlSeconds());
        String token = generateToken();

        ScriptResult result;
        try {
            result = redisClient.evalAcquire(lockKey.fullKey(), token, ttlSeconds);
        } catch (Exception e) {
            throw new DistLockException(ERROR_CODE_REDIS_FAILURE, "Redis 获取锁失败", e);
        }

        if (result.isSuccess()) {
            Long returnCode = result.value();
            if (returnCode != null && returnCode == 1L) {
                startWatchdog(lockKey, new LockToken(token), ttlSeconds);
                return new LockAcquireResult(true, request.key(), token, ttlSeconds, 0, (long) ttlSeconds);
            } else if (returnCode != null && returnCode == 0L) {
                return new LockAcquireResult(false, request.key(), null, 0, null, null);
            }
        }

        throw new DistLockException(ERROR_CODE_LOCK_HELD, "锁已被其他持有者持有");
    }

    public LockReleaseResult release(LockReleaseRequest request) {
        validateReleaseRequest(request);

        LockKey lockKey = new LockKey(request.key());
        LockToken lockToken = new LockToken(request.token());

        stopWatchdog(lockKey, lockToken);

        ScriptResult result;
        try {
            result = redisClient.evalRelease(lockKey.fullKey(), lockToken.value());
        } catch (Exception e) {
            throw new DistLockException(ERROR_CODE_REDIS_FAILURE, "Redis 释放锁失败", e);
        }

        if (result.isSuccess()) {
            return new LockReleaseResult(true, request.key(), null);
        }

        String failureReason = result.message();
        String errorCode;
        String errorMessage;

        switch (failureReason) {
            case "LOCK_NOT_EXIST" -> {
                errorCode = ERROR_CODE_LOCK_NOT_EXIST;
                errorMessage = "锁不存在或已过期";
            }
            case "WRONG_TOKEN" -> {
                errorCode = ERROR_CODE_WRONG_TOKEN;
                errorMessage = "令牌不匹配，无法释放非本方持有锁";
            }
            default -> {
                errorCode = ERROR_CODE_REDIS_FAILURE;
                errorMessage = "释放锁失败: " + failureReason;
            }
        }

        throw new DistLockException(errorCode, errorMessage);
    }

    public LockRenewResult renew(LockRenewRequest request) {
        validateRenewRequest(request);

        LockKey lockKey = new LockKey(request.key());
        LockToken lockToken = new LockToken(request.token());

        ScriptResult result;
        try {
            result = redisClient.evalRenew(
                    lockKey.fullKey(),
                    lockToken.value(),
                    LockConfig.DEFAULT_TTL_SECONDS,
                    LockConfig.MAX_RENEW_COUNT
            );
        } catch (Exception e) {
            throw new DistLockException(ERROR_CODE_REDIS_FAILURE, "Redis 续期锁失败", e);
        }

        if (result.isSuccess()) {
            Long renewCount = result.value();
            int count = renewCount != null ? renewCount.intValue() : 0;
            return new LockRenewResult(true, request.key(), request.token(), count, LockConfig.DEFAULT_TTL_SECONDS, null);
        }

        String failureReason = result.message();
        String errorCode;
        String errorMessage;

        switch (failureReason) {
            case "LOCK_NOT_EXIST" -> {
                errorCode = ERROR_CODE_LOCK_NOT_EXIST;
                errorMessage = "锁不存在或已过期";
            }
            case "WRONG_TOKEN" -> {
                errorCode = ERROR_CODE_WRONG_TOKEN;
                errorMessage = "令牌不匹配，无法续期非本方持有锁";
            }
            case "MAX_RENEW_EXCEEDED" -> {
                errorCode = ERROR_CODE_MAX_RENEW_EXCEEDED;
                errorMessage = "已达到最大续期次数 " + LockConfig.MAX_RENEW_COUNT;
            }
            default -> {
                errorCode = ERROR_CODE_REDIS_FAILURE;
                errorMessage = "续期锁失败: " + failureReason;
            }
        }

        throw new DistLockException(errorCode, errorMessage);
    }

    private void validateAcquireRequest(LockAcquireRequest request) {
        if (request == null) {
            throw new DistLockException(ERROR_CODE_NULL_INPUT, "请求不能为空");
        }
        if (request.key() == null || request.key().isBlank()) {
            throw new DistLockException(ERROR_CODE_NULL_INPUT, "锁键不能为空");
        }
        if (request.key().length() > LockConfig.MAX_LOCK_KEY_LENGTH) {
            throw new DistLockException(ERROR_CODE_KEY_TOO_LONG,
                    "锁键长度超过上限 " + LockConfig.MAX_LOCK_KEY_LENGTH);
        }
    }

    private void validateReleaseRequest(LockReleaseRequest request) {
        if (request == null) {
            throw new DistLockException(ERROR_CODE_NULL_INPUT, "请求不能为空");
        }
        if (request.key() == null || request.key().isBlank()) {
            throw new DistLockException(ERROR_CODE_NULL_INPUT, "锁键不能为空");
        }
        if (request.token() == null || request.token().isBlank()) {
            throw new DistLockException(ERROR_CODE_EMPTY_TOKEN, "令牌不能为空");
        }
        if (request.key().length() > LockConfig.MAX_LOCK_KEY_LENGTH) {
            throw new DistLockException(ERROR_CODE_KEY_TOO_LONG,
                    "锁键长度超过上限 " + LockConfig.MAX_LOCK_KEY_LENGTH);
        }
    }

    private void validateRenewRequest(LockRenewRequest request) {
        if (request == null) {
            throw new DistLockException(ERROR_CODE_NULL_INPUT, "请求不能为空");
        }
        if (request.key() == null || request.key().isBlank()) {
            throw new DistLockException(ERROR_CODE_NULL_INPUT, "锁键不能为空");
        }
        if (request.token() == null || request.token().isBlank()) {
            throw new DistLockException(ERROR_CODE_EMPTY_TOKEN, "令牌不能为空");
        }
        if (request.key().length() > LockConfig.MAX_LOCK_KEY_LENGTH) {
            throw new DistLockException(ERROR_CODE_KEY_TOO_LONG,
                    "锁键长度超过上限 " + LockConfig.MAX_LOCK_KEY_LENGTH);
        }
    }

    private int resolveTtl(Integer ttlSeconds) {
        if (ttlSeconds == null) {
            return LockConfig.DEFAULT_TTL_SECONDS;
        }
        if (ttlSeconds < LockConfig.MIN_TTL_SECONDS || ttlSeconds > LockConfig.MAX_TTL_SECONDS) {
            throw new DistLockException(ERROR_CODE_INVALID_TTL,
                    "TTL 必须在 " + LockConfig.MIN_TTL_SECONDS + " 到 " + LockConfig.MAX_TTL_SECONDS + " 秒之间");
        }
        return ttlSeconds;
    }

    private String generateToken() {
        byte[] bytes = new byte[LockConfig.TOKEN_LENGTH / 2];
        secureRandom.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private void startWatchdog(LockKey lockKey, LockToken lockToken, int ttlSeconds) {
        String watchdogKey = lockKey.fullKey() + ":" + lockToken.value();
        if (activeWatchdogs.containsKey(watchdogKey)) {
            return;
        }

        Runnable task = () -> {
            try {
                redisClient.evalRenew(
                        lockKey.fullKey(),
                        lockToken.value(),
                        ttlSeconds,
                        LockConfig.MAX_RENEW_COUNT
                );
            } catch (Exception ignored) {
            }
        };

        int initialDelay = ttlSeconds / 3;
        int period = ttlSeconds / 3;

        ScheduledFuture<?> future = watchdogExecutor.scheduleAtFixedRate(
                task,
                initialDelay,
                period,
                TimeUnit.SECONDS
        );

        activeWatchdogs.put(watchdogKey, new WatchdogContext(future, lockKey, lockToken));
    }

    private void stopWatchdog(LockKey lockKey, LockToken lockToken) {
        String watchdogKey = lockKey.fullKey() + ":" + lockToken.value();
        WatchdogContext context = activeWatchdogs.remove(watchdogKey);
        if (context != null && context.future != null) {
            context.future.cancel(false);
        }
    }

    private record WatchdogContext(
            ScheduledFuture<?> future,
            LockKey lockKey,
            LockToken lockToken
    ) {
    }
}
