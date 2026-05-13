package com.devtools.whooksig;

import java.util.HashMap;
import java.util.Map;

public record WHookSigConfig(
        int allowedClockSkewSeconds,
        int replayWindowSeconds,
        int maxBodyBytes,
        Map<String, byte[]> keyVersions
) {

    public static final int DEFAULT_ALLOWED_CLOCK_SKEW_SECONDS = 300;
    public static final int DEFAULT_REPLAY_WINDOW_SECONDS = 300;
    public static final int DEFAULT_MAX_BODY_BYTES = 1048576;

    public static final String TIMESTAMP_HEADER = "X-Webhook-Timestamp";
    public static final String SIGNATURE_HEADER = "X-Webhook-Signature";
    public static final String KEY_VERSION_HEADER = "X-Webhook-Key-Version";

    /**
     * 创建默认配置。
     * 常量时间比对义务：无直接比对操作。
     * 原始体引用生命周期：仅配置参数，不持有体引用。
     * 最坏情况规范化扫描时间上界：无扫描。
     * 线程安全：只读配置快照，所有字段不可变。
     */
    public static WHookSigConfig createDefault(Map<String, byte[]> keyVersions) {
        Map<String, byte[]> snapshot = new HashMap<>();
        if (keyVersions != null) {
            snapshot.putAll(keyVersions);
        }
        return new WHookSigConfig(
                DEFAULT_ALLOWED_CLOCK_SKEW_SECONDS,
                DEFAULT_REPLAY_WINDOW_SECONDS,
                DEFAULT_MAX_BODY_BYTES,
                snapshot
        );
    }

    /**
     * 创建自定义配置。
     * 常量时间比对义务：无直接比对操作。
     * 原始体引用生命周期：仅配置参数，不持有体引用。
     * 最坏情况规范化扫描时间上界：无扫描。
     * 线程安全：只读配置快照，所有字段不可变。
     */
    public static WHookSigConfig of(
            int allowedClockSkewSeconds,
            int replayWindowSeconds,
            int maxBodyBytes,
            Map<String, byte[]> keyVersions
    ) {
        Map<String, byte[]> snapshot = new HashMap<>();
        if (keyVersions != null) {
            snapshot.putAll(keyVersions);
        }
        return new WHookSigConfig(
                allowedClockSkewSeconds,
                replayWindowSeconds,
                maxBodyBytes,
                snapshot
        );
    }
}
