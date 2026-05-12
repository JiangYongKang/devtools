package com.devtools.backoff;

public record BackoffRequest(
        Long initialDelay,
        Long multiplier,
        Long maxDelay,
        Integer maxSteps,
        BackoffTimeUnit timeUnit,
        BackoffJitterType jitterType,
        Double jitterMagnitude,
        Long jitterSeed
) {

    public BackoffRequest {
        if (timeUnit == null) {
            timeUnit = BackoffTimeUnit.MILLISECONDS;
        }
        if (jitterType == null) {
            jitterType = BackoffJitterType.NONE;
        }
    }
}
