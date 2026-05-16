package com.devtools.cliretrytpl;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.stereotype.Service;

@Service
public class RetryTemplateService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_INVALID_TEMPLATE = "INVALID_TEMPLATE_NAME";
    private static final String ERROR_CODE_ZERO_TIMEOUT = "ZERO_TIMEOUT_NOT_ALLOWED";
    private static final String ERROR_CODE_INVALID_MAX_ATTEMPTS = "INVALID_MAX_ATTEMPTS";
    private static final String ERROR_CODE_INVALID_INITIAL_DELAY = "INVALID_INITIAL_DELAY";
    private static final String ERROR_CODE_INVALID_JITTER_RATIO = "INVALID_JITTER_RATIO";
    private static final String ERROR_CODE_NEGATIVE_BUDGET = "NEGATIVE_BUDGET_NOT_ALLOWED";

    private static final int MAX_MAX_ATTEMPTS = 100;
    private static final long MAX_INITIAL_DELAY_MS = 300_000L;
    private static final double MAX_JITTER_RATIO = 0.5;

    private final ConcurrentHashMap<String, CircuitBreakerState> circuitBreakerStates = new ConcurrentHashMap<>();
    private final Random random = new Random();

    private static class CircuitBreakerState {
        final AtomicInteger failureCount = new AtomicInteger(0);
        volatile long openTimeMs = 0;
        final AtomicInteger halfOpenAttempts = new AtomicInteger(0);
    }

    public ErrorClassification classifyError(String errorCode) {
        if (errorCode == null) {
            return ErrorClassification.NON_RETRYABLE;
        }
        if (errorCode.contains("TIMEOUT") || errorCode.contains("RETRYABLE")
                || errorCode.contains("TRANSIENT") || errorCode.contains("NETWORK")) {
            return ErrorClassification.RETRYABLE;
        }
        return ErrorClassification.NON_RETRYABLE;
    }

    public void validateConfig(RetryTemplateConfig config) {
        if (config == null) {
            throw new RetryTemplateException(ERROR_CODE_NULL_INPUT, "Config cannot be null");
        }

        String templateName = config.templateName();
        if (templateName == null || templateName.isBlank()) {
            throw new RetryTemplateException(ERROR_CODE_INVALID_TEMPLATE,
                    "Template name cannot be null or blank");
        }
        if (templateName.length() > 100) {
            throw new RetryTemplateException(ERROR_CODE_INVALID_TEMPLATE,
                    "Template name exceeds maximum length (100): " + templateName.length());
        }

        Integer maxAttempts = config.maxAttempts();
        if (maxAttempts == null) {
            throw new RetryTemplateException(ERROR_CODE_NULL_INPUT, "maxAttempts cannot be null");
        }
        if (maxAttempts < 1) {
            throw new RetryTemplateException(ERROR_CODE_INVALID_MAX_ATTEMPTS,
                    "maxAttempts must be at least 1: " + maxAttempts);
        }
        if (maxAttempts > MAX_MAX_ATTEMPTS) {
            throw new RetryTemplateException(ERROR_CODE_INVALID_MAX_ATTEMPTS,
                    "maxAttempts exceeds maximum (" + MAX_MAX_ATTEMPTS + "): " + maxAttempts);
        }

        Long initialDelayMs = config.initialDelayMs();
        if (initialDelayMs == null) {
            throw new RetryTemplateException(ERROR_CODE_NULL_INPUT, "initialDelayMs cannot be null");
        }
        if (initialDelayMs < 0) {
            throw new RetryTemplateException(ERROR_CODE_INVALID_INITIAL_DELAY,
                    "initialDelayMs must be non-negative: " + initialDelayMs);
        }
        if (initialDelayMs > MAX_INITIAL_DELAY_MS) {
            throw new RetryTemplateException(ERROR_CODE_INVALID_INITIAL_DELAY,
                    "initialDelayMs exceeds maximum (" + MAX_INITIAL_DELAY_MS + "ms): " + initialDelayMs);
        }

        Long perAttemptTimeoutMs = config.perAttemptTimeoutMs();
        if (perAttemptTimeoutMs != null && perAttemptTimeoutMs <= 0) {
            throw new RetryTemplateException(ERROR_CODE_ZERO_TIMEOUT,
                    "perAttemptTimeoutMs must be positive if provided: " + perAttemptTimeoutMs);
        }

        Double jitterRatio = config.jitterRatio();
        if (jitterRatio != null) {
            if (jitterRatio < 0.0 || jitterRatio > MAX_JITTER_RATIO) {
                throw new RetryTemplateException(ERROR_CODE_INVALID_JITTER_RATIO,
                        "jitterRatio must be between 0.0 and " + MAX_JITTER_RATIO + ": " + jitterRatio);
            }
        }
    }

    public void validateChainBudget(Long chainBudgetMs) {
        if (chainBudgetMs != null && chainBudgetMs < 0) {
            throw new RetryTemplateException(ERROR_CODE_NEGATIVE_BUDGET,
                    "chainBudgetMs must be non-negative if provided: " + chainBudgetMs);
        }
    }

    public long calculateBackoffDelay(int attemptNumber, BackoffStrategy strategy,
            long initialDelayMs, Long maxDelayMs) {
        long delay = initialDelayMs;

        switch (strategy) {
            case FIXED:
                delay = initialDelayMs;
                break;
            case EXPONENTIAL:
                delay = initialDelayMs * (1L << (attemptNumber - 1));
                break;
            case LINEAR:
                delay = initialDelayMs * attemptNumber;
                break;
        }

        if (maxDelayMs != null && delay > maxDelayMs) {
            delay = maxDelayMs;
        }

        return delay;
    }

    public long applyJitter(long baseDelay, Double jitterRatio) {
        if (jitterRatio == null || jitterRatio <= 0.0) {
            return baseDelay;
        }

        double jitterRange = baseDelay * jitterRatio;
        double jitter = random.nextDouble() * jitterRange;

        return baseDelay + (long) jitter;
    }

    public RetryTemplateResult execute(RetryTemplateConfig config, Long chainBudgetMs,
            RetryLifecycleHook hook, MockOperation operation) {
        validateConfig(config);
        validateChainBudget(chainBudgetMs);

        String templateName = config.templateName();
        int maxAttempts = config.maxAttempts();
        BackoffStrategy backoffStrategy = config.backoffStrategy();
        long initialDelayMs = config.initialDelayMs();
        Long maxDelayMs = config.maxDelayMs();
        Double jitterRatio = config.jitterRatio();
        IdempotencyStrategy idempotencyStrategy = config.idempotencyStrategy();
        boolean circuitBreakerEnabled = config.circuitBreakerEnabled();
        Integer failureThreshold = config.circuitBreakerFailureThreshold();

        List<RetryAttemptResult> attempts = new ArrayList<>();
        long totalElapsedMs = 0;
        long remainingBudgetMs = chainBudgetMs != null ? chainBudgetMs : Long.MAX_VALUE;
        boolean circuitTriggered = false;
        TerminationCode terminationCode = TerminationCode.MAX_ATTEMPTS_EXHAUSTED;

        CircuitBreakerState cbState = null;
        if (circuitBreakerEnabled) {
            cbState = circuitBreakerStates.computeIfAbsent(templateName, k -> new CircuitBreakerState());
        }

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            long attemptStartMs = System.currentTimeMillis();

            if (circuitBreakerEnabled && cbState != null) {
                if (isCircuitOpen(cbState, config)) {
                    circuitTriggered = true;
                    terminationCode = TerminationCode.CIRCUIT_OPEN;
                    if (hook != null) {
                        hook.onCircuitBreak(config);
                    }
                    break;
                }
            }

            if (hook != null) {
                hook.beforeAttempt(attempt, config);
            }

            long delayMs = 0;
            if (attempt > 1) {
                delayMs = calculateBackoffDelay(attempt, backoffStrategy, initialDelayMs, maxDelayMs);
                delayMs = applyJitter(delayMs, jitterRatio);

                if (delayMs > remainingBudgetMs) {
                    terminationCode = TerminationCode.BUDGET_EXHAUSTED;
                    break;
                }

                try {
                    Thread.sleep(Math.min(delayMs, 100));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }

            OperationResult opResult;
            if (operation != null) {
                opResult = operation.execute(attempt);
            } else {
                opResult = new OperationResult(attempt == 1, "MOCK_ERROR_" + attempt);
            }

            long attemptElapsedMs = System.currentTimeMillis() - attemptStartMs;
            totalElapsedMs += attemptElapsedMs;
            remainingBudgetMs = Math.max(0, remainingBudgetMs - attemptElapsedMs - delayMs);

            ErrorClassification classification;
            if (opResult.success) {
                classification = null;
            } else {
                classification = classifyError(opResult.errorCode);
            }

            RetryAttemptResult attemptResult = new RetryAttemptResult(
                    attempt,
                    opResult.success,
                    attempt == 1 ? null : delayMs,
                    attemptElapsedMs,
                    opResult.success ? null : opResult.errorCode,
                    classification
            );
            attempts.add(attemptResult);

            if (hook != null) {
                hook.afterAttempt(attempt, attemptResult, config);
            }

            if (circuitBreakerEnabled && cbState != null && !opResult.success) {
                int failures = cbState.failureCount.incrementAndGet();
                if (failureThreshold != null && failures >= failureThreshold) {
                    cbState.openTimeMs = System.currentTimeMillis();
                }
            }

            if (opResult.success) {
                terminationCode = TerminationCode.SUCCESS;
                if (circuitBreakerEnabled && cbState != null) {
                    cbState.failureCount.set(0);
                }
                break;
            }

            if (classification == ErrorClassification.NON_RETRYABLE) {
                terminationCode = TerminationCode.NON_RETRYABLE_ERROR;
                break;
            }
        }

        RetryTemplateResult result = new RetryTemplateResult(
                templateName,
                terminationCode,
                attempts.size(),
                totalElapsedMs,
                remainingBudgetMs == Long.MAX_VALUE ? null : remainingBudgetMs,
                attempts,
                idempotencyStrategy,
                circuitTriggered
        );

        if (hook != null) {
            hook.onTermination(result, config);
        }

        return result;
    }

    private boolean isCircuitOpen(CircuitBreakerState state, RetryTemplateConfig config) {
        if (state.openTimeMs == 0) {
            return false;
        }

        long waitDuration = config.circuitBreakerWaitDurationMs() != null
                ? config.circuitBreakerWaitDurationMs()
                : 60_000L;

        if (System.currentTimeMillis() - state.openTimeMs >= waitDuration) {
            Integer halfOpenPermits = config.halfOpenPermits() != null
                    ? config.halfOpenPermits()
                    : 1;

            while (true) {
                int currentAttempts = state.halfOpenAttempts.get();
                if (currentAttempts >= halfOpenPermits) {
                    break;
                }
                if (state.halfOpenAttempts.compareAndSet(currentAttempts, currentAttempts + 1)) {
                    return false;
                }
            }
        }

        return true;
    }

    public RetryTemplateResult classifyAndExecute(RetryTemplateRequest request) {
        if (request.forcedClassification() != null) {
            return executeWithClassification(request, request.forcedClassification());
        }

        ErrorClassification classification = classifyError(request.errorCodeToClassify());
        return executeWithClassification(request, classification);
    }

    private RetryTemplateResult executeWithClassification(RetryTemplateRequest request,
            ErrorClassification classification) {
        RetryTemplateConfig config = new RetryTemplateConfig(
                request.templateName(),
                request.maxAttempts(),
                request.backoffStrategy(),
                request.initialDelayMs(),
                request.maxDelayMs(),
                request.jitterRatio(),
                null,
                request.idempotencyStrategy(),
                request.circuitBreakerEnabled(),
                null,
                request.halfOpenPermits(),
                null
        );

        MockOperation operation = (attempt) -> {
            if (classification == ErrorClassification.NON_RETRYABLE) {
                return new OperationResult(false, request.errorCodeToClassify() != null
                        ? request.errorCodeToClassify()
                        : "NON_RETRYABLE_ERROR");
            }
            return new OperationResult(attempt == request.maxAttempts(),
                    "TRANSIENT_ERROR_" + attempt);
        };

        return execute(config, request.chainBudgetMs(), null, operation);
    }

    public interface MockOperation {
        OperationResult execute(int attemptNumber);
    }

    public static class OperationResult {
        public final boolean success;
        public final String errorCode;

        public OperationResult(boolean success, String errorCode) {
            this.success = success;
            this.errorCode = errorCode;
        }
    }

    public static int getMaxMaxAttempts() {
        return MAX_MAX_ATTEMPTS;
    }

    public static long getMaxInitialDelayMs() {
        return MAX_INITIAL_DELAY_MS;
    }

    public static double getMaxJitterRatio() {
        return MAX_JITTER_RATIO;
    }
}
