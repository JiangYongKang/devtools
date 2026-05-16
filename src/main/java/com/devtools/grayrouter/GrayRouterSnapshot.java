package com.devtools.grayrouter;

import java.util.Map;

public record GrayRouterSnapshot(
        String namespace,
        String version,
        Map<String, GrayRouterConfig> routes
) {
    public GrayRouterSnapshot {
        if (routes == null) {
            throw new GrayRouterException("INVALID_SNAPSHOT", "routes cannot be null");
        }
    }
}
