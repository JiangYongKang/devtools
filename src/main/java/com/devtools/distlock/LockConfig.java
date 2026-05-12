package com.devtools.distlock;

public final class LockConfig {

    public static final String LOCK_KEY_PREFIX = "distlock:";

    public static final int DEFAULT_TTL_SECONDS = 30;

    public static final int MAX_TTL_SECONDS = 300;

    public static final int MIN_TTL_SECONDS = 5;

    public static final int MAX_LOCK_KEY_LENGTH = 200;

    public static final int MAX_RENEW_COUNT = 20;

    public static final int TOKEN_LENGTH = 32;

    private LockConfig() {
    }
}
