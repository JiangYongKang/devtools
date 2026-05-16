package com.devtools.cliretrytpl.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.cliretrytpl.BackoffStrategy;
import com.devtools.cliretrytpl.ErrorClassification;
import com.devtools.cliretrytpl.IdempotencyStrategy;
import com.devtools.cliretrytpl.RetryAttemptResult;
import com.devtools.cliretrytpl.RetryTemplateConfig;
import com.devtools.cliretrytpl.RetryTemplateException;
import com.devtools.cliretrytpl.RetryTemplateResult;
import com.devtools.cliretrytpl.RetryTemplateService;
import com.devtools.cliretrytpl.TerminationCode;

class RetryTemplateServiceCoreTest {

    private RetryTemplateService service;

    @BeforeEach
    void setUp() {
        service = new RetryTemplateService();
    }

    @Test
    void testFirstAttemptSuccess() {
        RetryTemplateConfig config = new RetryTemplateConfig(
                "test-template",
                3,
                BackoffStrategy.EXPONENTIAL,
                10L,
                100L,
                null,
                null,
                IdempotencyStrategy.AT_LEAST_ONCE,
                false,
                null,
                null,
                null
        );

        RetryTemplateService.MockOperation operation = attempt ->
                new RetryTemplateService.OperationResult(true, null);

        RetryTemplateResult result = service.execute(config, null, null, operation);

        assertNotNull(result);
        assertEquals("test-template", result.templateName());
        assertEquals(TerminationCode.SUCCESS, result.terminationCode());
        assertEquals(1, result.totalAttempts());
        assertEquals(1, result.attempts().size());
        assertTrue(result.attempts().get(0).success());
    }

    @Test
    void testRetrySuccessAfterMultipleAttempts() {
        RetryTemplateConfig config = new RetryTemplateConfig(
                "test-template",
                3,
                BackoffStrategy.EXPONENTIAL,
                10L,
                100L,
                null,
                null,
                IdempotencyStrategy.AT_LEAST_ONCE,
                false,
                null,
                null,
                null
        );

        AtomicInteger callCount = new AtomicInteger(0);
        RetryTemplateService.MockOperation operation = attempt -> {
            callCount.incrementAndGet();
            return new RetryTemplateService.OperationResult(attempt == 2, "TIMEOUT_ERROR");
        };

        RetryTemplateResult result = service.execute(config, null, null, operation);

        assertNotNull(result);
        assertEquals(TerminationCode.SUCCESS, result.terminationCode());
        assertEquals(2, result.totalAttempts());
        assertEquals(2, callCount.get());
        assertFalse(result.attempts().get(0).success());
        assertTrue(result.attempts().get(1).success());
    }

    @Test
    void testNonRetryableErrorTerminatesImmediately() {
        RetryTemplateConfig config = new RetryTemplateConfig(
                "test-template",
                5,
                BackoffStrategy.EXPONENTIAL,
                10L,
                100L,
                null,
                null,
                IdempotencyStrategy.AT_LEAST_ONCE,
                false,
                null,
                null,
                null
        );

        AtomicInteger callCount = new AtomicInteger(0);
        RetryTemplateService.MockOperation operation = attempt -> {
            callCount.incrementAndGet();
            return new RetryTemplateService.OperationResult(false, "PERMANENT_ERROR");
        };

        RetryTemplateResult result = service.execute(config, null, null, operation);

        assertNotNull(result);
        assertEquals(TerminationCode.NON_RETRYABLE_ERROR, result.terminationCode());
        assertEquals(1, result.totalAttempts());
        assertEquals(1, callCount.get());
        assertEquals(ErrorClassification.NON_RETRYABLE, result.attempts().get(0).errorClassification());
    }

    @Test
    void testMaxAttemptsExhausted() {
        RetryTemplateConfig config = new RetryTemplateConfig(
                "test-template",
                3,
                BackoffStrategy.EXPONENTIAL,
                10L,
                100L,
                null,
                null,
                IdempotencyStrategy.AT_LEAST_ONCE,
                false,
                null,
                null,
                null
        );

        RetryTemplateService.MockOperation operation = attempt ->
                new RetryTemplateService.OperationResult(false, "TRANSIENT_ERROR");

        RetryTemplateResult result = service.execute(config, null, null, operation);

        assertNotNull(result);
        assertEquals(TerminationCode.MAX_ATTEMPTS_EXHAUSTED, result.terminationCode());
        assertEquals(3, result.totalAttempts());
        for (RetryAttemptResult attempt : result.attempts()) {
            assertFalse(attempt.success());
            assertEquals(ErrorClassification.RETRYABLE, attempt.errorClassification());
        }
    }

    @Test
    void testErrorClassificationRetryable() {
        assertEquals(ErrorClassification.RETRYABLE, service.classifyError("TIMEOUT_ERROR"));
        assertEquals(ErrorClassification.RETRYABLE, service.classifyError("RETRYABLE_ERROR"));
        assertEquals(ErrorClassification.RETRYABLE, service.classifyError("TRANSIENT_ERROR"));
        assertEquals(ErrorClassification.RETRYABLE, service.classifyError("NETWORK_ERROR"));
    }

    @Test
    void testErrorClassificationNonRetryable() {
        assertEquals(ErrorClassification.NON_RETRYABLE, service.classifyError("PERMANENT_ERROR"));
        assertEquals(ErrorClassification.NON_RETRYABLE, service.classifyError("INVALID_INPUT"));
        assertEquals(ErrorClassification.NON_RETRYABLE, service.classifyError(null));
    }

    @Test
    void testBackoffStrategies() {
        long initialDelay = 100L;

        assertEquals(100L, service.calculateBackoffDelay(1, BackoffStrategy.FIXED, initialDelay, null));
        assertEquals(100L, service.calculateBackoffDelay(2, BackoffStrategy.FIXED, initialDelay, null));

        assertEquals(100L, service.calculateBackoffDelay(1, BackoffStrategy.EXPONENTIAL, initialDelay, null));
        assertEquals(200L, service.calculateBackoffDelay(2, BackoffStrategy.EXPONENTIAL, initialDelay, null));
        assertEquals(400L, service.calculateBackoffDelay(3, BackoffStrategy.EXPONENTIAL, initialDelay, null));

        assertEquals(100L, service.calculateBackoffDelay(1, BackoffStrategy.LINEAR, initialDelay, null));
        assertEquals(200L, service.calculateBackoffDelay(2, BackoffStrategy.LINEAR, initialDelay, null));
        assertEquals(300L, service.calculateBackoffDelay(3, BackoffStrategy.LINEAR, initialDelay, null));
    }

    @Test
    void testBackoffWithMaxDelay() {
        long initialDelay = 100L;
        long maxDelay = 250L;

        assertEquals(100L, service.calculateBackoffDelay(1, BackoffStrategy.EXPONENTIAL, initialDelay, maxDelay));
        assertEquals(200L, service.calculateBackoffDelay(2, BackoffStrategy.EXPONENTIAL, initialDelay, maxDelay));
        assertEquals(250L, service.calculateBackoffDelay(3, BackoffStrategy.EXPONENTIAL, initialDelay, maxDelay));
    }

    @Test
    void testJitterApplication() {
        long baseDelay = 100L;
        double jitterRatio = 0.5;

        for (int i = 0; i < 100; i++) {
            long jittered = service.applyJitter(baseDelay, jitterRatio);
            assertTrue(jittered >= baseDelay, "Jittered delay should be >= base delay");
            assertTrue(jittered <= baseDelay + (long) (baseDelay * jitterRatio),
                    "Jittered delay should be within jitter range");
        }

        assertEquals(baseDelay, service.applyJitter(baseDelay, null));
        assertEquals(baseDelay, service.applyJitter(baseDelay, 0.0));
    }

    @Test
    void testJitterMonotonic() {
        long baseDelay = 100L;
        double jitterRatio = 0.5;

        for (int i = 0; i < 100; i++) {
            long jittered = service.applyJitter(baseDelay, jitterRatio);
            assertTrue(jittered >= baseDelay, "Jittered delay should never be less than base delay");
        }
    }
}
