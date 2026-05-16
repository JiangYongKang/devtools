package com.devtools.healthaggregate;

import java.util.List;

public record HealthCheckResult(
        HealthCheckStatus overallStatus,
        Long totalLatencyMs,
        Integer totalChecked,
        Integer healthyCount,
        Integer unhealthyCount,
        Integer timeoutCount,
        Integer skippedCount,
        String emptyReason,
        Integer suggestedDegradeLevel,
        List<HealthCheckItemResult> items
) {
    public static HealthCheckResult empty(String reason) {
        return new HealthCheckResult(
                HealthCheckStatus.SKIPPED,
                0L,
                0,
                0,
                0,
                0,
                0,
                reason,
                null,
                List.of()
        );
    }
}
