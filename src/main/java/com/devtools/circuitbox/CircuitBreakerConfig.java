package com.devtools.circuitbox;

public record CircuitBreakerConfig(
        String key,
        FailureType failureType,
        Integer windowSize,
        Double failureRateThreshold,
        Integer consecutiveFailureThreshold,
        Integer halfOpenPermittedCount,
        Long waitDurationInOpenStateMs
) {
}
