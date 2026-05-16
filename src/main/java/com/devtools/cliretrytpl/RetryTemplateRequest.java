package com.devtools.cliretrytpl;

public record RetryTemplateRequest(
        String templateName,
        Long chainBudgetMs,
        Integer maxAttempts,
        BackoffStrategy backoffStrategy,
        Long initialDelayMs,
        Long maxDelayMs,
        Double jitterRatio,
        IdempotencyStrategy idempotencyStrategy,
        Boolean circuitBreakerEnabled,
        Integer halfOpenPermits,
        String idempotencyKey,
        String errorCodeToClassify,
        ErrorClassification forcedClassification
) {

    public RetryTemplateRequest {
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
}
