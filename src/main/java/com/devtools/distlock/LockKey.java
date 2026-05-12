package com.devtools.distlock;

public final class LockKey {

    private final String rawKey;

    private final String fullKey;

    public LockKey(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            throw new DistLockException("NULL_INPUT", "LockKey 不能为空");
        }
        if (rawKey.length() > LockConfig.MAX_LOCK_KEY_LENGTH) {
            throw new DistLockException("KEY_TOO_LONG",
                    "LockKey 长度超过上限 " + LockConfig.MAX_LOCK_KEY_LENGTH);
        }
        this.rawKey = rawKey;
        this.fullKey = LockConfig.LOCK_KEY_PREFIX + rawKey;
    }

    public String rawKey() {
        return rawKey;
    }

    public String fullKey() {
        return fullKey;
    }
}
