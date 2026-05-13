package com.devtools.msgidem;

public record MsgIdemConfig(
        long windowSeconds,
        int maxRetryBudget,
        int maxMetadataSize,
        int maxMessageSize
) {

    public static final long DEFAULT_WINDOW_SECONDS = 3600;
    public static final int DEFAULT_MAX_RETRY_BUDGET = 3;
    public static final int DEFAULT_MAX_METADATA_SIZE = 4096;
    public static final int DEFAULT_MAX_MESSAGE_SIZE = 65536;

    public static MsgIdemConfig defaultConfig() {
        return new MsgIdemConfig(
                DEFAULT_WINDOW_SECONDS,
                DEFAULT_MAX_RETRY_BUDGET,
                DEFAULT_MAX_METADATA_SIZE,
                DEFAULT_MAX_MESSAGE_SIZE
        );
    }

    public MsgIdemConfig withWindowSeconds(long windowSeconds) {
        return new MsgIdemConfig(windowSeconds, maxRetryBudget, maxMetadataSize, maxMessageSize);
    }

    public MsgIdemConfig withMaxRetryBudget(int maxRetryBudget) {
        return new MsgIdemConfig(windowSeconds, maxRetryBudget, maxMetadataSize, maxMessageSize);
    }
}
