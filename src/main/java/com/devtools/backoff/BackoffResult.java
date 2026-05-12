package com.devtools.backoff;

import java.util.List;

public record BackoffResult(
        Long initialDelay,
        Long multiplier,
        Long maxDelay,
        Integer maxSteps,
        BackoffTimeUnit timeUnit,
        BackoffJitterType jitterType,
        Double jitterMagnitude,
        Long jitterSeed,
        List<Long> intervals,
        boolean truncated
) {
}
