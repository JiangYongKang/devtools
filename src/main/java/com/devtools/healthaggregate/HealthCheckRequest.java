package com.devtools.healthaggregate;

import java.util.List;

public record HealthCheckRequest(
        List<HealthCheckItem> dependencies,
        Integer globalTimeoutMs,
        Integer maxConcurrency,
        Integer defaultItemTimeoutMs,
        Boolean includeDetailedErrors
) {
    public int globalTimeoutMsOrDefault() {
        return globalTimeoutMs != null ? globalTimeoutMs : 5000;
    }

    public int maxConcurrencyOrDefault() {
        return maxConcurrency != null ? maxConcurrency : 4;
    }

    public int defaultItemTimeoutMsOrDefault() {
        return defaultItemTimeoutMs != null ? defaultItemTimeoutMs : 2000;
    }

    public boolean includeDetailedErrorsOrDefault() {
        return includeDetailedErrors != null && includeDetailedErrors;
    }
}
