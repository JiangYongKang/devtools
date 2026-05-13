package com.devtools.cfghot;

import java.time.Duration;
import java.util.Objects;
import java.util.Set;

public record CfgHotRegistrationConfig(
        String registrationId,
        String rootPath,
        String relativeFilePath,
        Set<String> allowedExtensions,
        Duration debounceInterval,
        int maxFileSizeBytes,
        int maxQueueDepth,
        int maxRetries,
        Duration retryInterval
) {

    public static final int DEFAULT_MAX_FILE_SIZE_BYTES = 1024 * 1024;
    public static final int DEFAULT_MAX_QUEUE_DEPTH = 64;
    public static final int DEFAULT_MAX_RETRIES = 3;
    public static final Duration DEFAULT_RETRY_INTERVAL = Duration.ofMillis(500);
    public static final Duration DEFAULT_DEBOUNCE_INTERVAL = Duration.ofMillis(300);

    public CfgHotRegistrationConfig {
        Objects.requireNonNull(registrationId, "registrationId must not be null");
        Objects.requireNonNull(rootPath, "rootPath must not be null");
        Objects.requireNonNull(relativeFilePath, "relativeFilePath must not be null");
        if (allowedExtensions == null || allowedExtensions.isEmpty()) {
            allowedExtensions = Set.of(".json", ".yaml", ".yml", ".properties", ".conf");
        }
        if (debounceInterval == null) {
            debounceInterval = DEFAULT_DEBOUNCE_INTERVAL;
        }
        if (maxFileSizeBytes <= 0) {
            maxFileSizeBytes = DEFAULT_MAX_FILE_SIZE_BYTES;
        }
        if (maxQueueDepth <= 0) {
            maxQueueDepth = DEFAULT_MAX_QUEUE_DEPTH;
        }
        if (maxRetries < 0) {
            maxRetries = DEFAULT_MAX_RETRIES;
        }
        if (retryInterval == null) {
            retryInterval = DEFAULT_RETRY_INTERVAL;
        }
    }

    public static CfgHotRegistrationConfig createDefault(String registrationId, String rootPath, String relativeFilePath) {
        return new CfgHotRegistrationConfig(
                registrationId,
                rootPath,
                relativeFilePath,
                Set.of(".json", ".yaml", ".yml", ".properties", ".conf"),
                DEFAULT_DEBOUNCE_INTERVAL,
                DEFAULT_MAX_FILE_SIZE_BYTES,
                DEFAULT_MAX_QUEUE_DEPTH,
                DEFAULT_MAX_RETRIES,
                DEFAULT_RETRY_INTERVAL
        );
    }
}
