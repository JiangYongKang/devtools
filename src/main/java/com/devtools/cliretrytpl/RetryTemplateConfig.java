package com.devtools.cliretrytpl;

public record RetryTemplateConfig(
        String templateName,
        Integer maxAttempts,
        BackoffStrategy backoffStrategy,
        Long initialDelayMs,
        Long maxDelayMs,
        Double jitterRatio,
        Long perAttemptTimeoutMs,
        IdempotencyStrategy idempotencyStrategy,
        Boolean circuitBreakerEnabled,
        Integer circuitBreakerFailureThreshold,
        Integer halfOpenPermits,
        Long circuitBreakerWaitDurationMs
) {

    public RetryTemplateConfig {
        if (backoffStrategy == null) {
            backoffStrategy = BackoffStrategy.EXPONENTIAL;
        }
        if (idempotencyStrategy == null) {
            idempotencyStrategy = IdempotencyStrategy.AT_LEAST_ONCE;
        }
        if (circuitBreakerEnabled == null) {
            circuitBreakerEnabled = false;
        }
    }

    public boolean isThreadSafe() {
        return true;
    }

    public int getContextSlotDepth() {
        return maxAttempts != null ? maxAttempts : 5;
    }
}
