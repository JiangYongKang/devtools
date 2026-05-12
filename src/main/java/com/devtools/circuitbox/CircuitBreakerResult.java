package com.devtools.circuitbox;

public record CircuitBreakerResult(
        String key,
        FailureType failureType,
        CircuitBreakerState state,
        boolean permitted,
        boolean isSuccess,
        boolean stateChanged,
        int consecutiveFailures,
        int windowTotalRequests,
        int windowFailureRequests
) {
}
