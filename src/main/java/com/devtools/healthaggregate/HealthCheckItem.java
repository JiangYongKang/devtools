package com.devtools.healthaggregate;

import java.util.Map;

public record HealthCheckItem(
        String id,
        DependencyType type,
        String endpoint,
        Map<String, Object> config,
        Integer timeoutMs,
        Boolean enabled
) {
    public boolean enabledOrDefault() {
        return enabled == null || enabled;
    }

    public int timeoutMsOrDefault(int defaultTimeout) {
        return timeoutMs != null ? timeoutMs : defaultTimeout;
    }
}
