package com.devtools.healthaggregate;

public record HealthCheckItemResult(
        String id,
        DependencyType type,
        HealthCheckStatus status,
        Long latencyMs,
        String errorCode,
        String errorMessage,
        String skipReason,
        Integer suggestedDegradeLevel,
        Integer consecutiveFailureCount
) {
    public static HealthCheckItemResult healthy(String id, DependencyType type, long latencyMs) {
        return new HealthCheckItemResult(id, type, HealthCheckStatus.HEALTHY, latencyMs,
                null, null, null, null, null);
    }

    public static HealthCheckItemResult unhealthy(String id, DependencyType type, long latencyMs,
                                                   String errorCode, String errorMessage) {
        return new HealthCheckItemResult(id, type, HealthCheckStatus.UNHEALTHY, latencyMs,
                errorCode, errorMessage, null, null, null);
    }

    public static HealthCheckItemResult timeout(String id, DependencyType type) {
        return new HealthCheckItemResult(id, type, HealthCheckStatus.TIMEOUT, null,
                "TIMEOUT", "Check timed out", null, null, null);
    }

    public static HealthCheckItemResult skipped(String id, DependencyType type, String reason) {
        return new HealthCheckItemResult(id, type, HealthCheckStatus.SKIPPED, null,
                null, null, reason, null, null);
    }
}
