package com.devtools.cfghot.api;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record CfgHotApiRequest(
        String registrationId,
        String rootPath,
        String relativeFilePath,
        List<String> allowedExtensions,
        Long debounceIntervalMs,
        Integer maxFileSizeBytes,
        Integer maxQueueDepth,
        Integer maxRetries,
        Long retryIntervalMs
) {
    public CfgHotApiRequest {
        if (allowedExtensions == null) {
            allowedExtensions = List.of(".json", ".yaml", ".yml", ".properties", ".conf");
        }
    }
}
