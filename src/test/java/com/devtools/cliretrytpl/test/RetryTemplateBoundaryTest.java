package com.devtools.cliretrytpl.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.cliretrytpl.BackoffStrategy;
import com.devtools.cliretrytpl.IdempotencyStrategy;
import com.devtools.cliretrytpl.RetryTemplateConfig;
import com.devtools.cliretrytpl.RetryTemplateException;
import com.devtools.cliretrytpl.RetryTemplateService;

class RetryTemplateBoundaryTest {

    private RetryTemplateService service;

    @BeforeEach
    void setUp() {
        service = new RetryTemplateService();
    }

    @Test
    void testValidateNullConfig() {
        RetryTemplateException exception = assertThrows(RetryTemplateException.class,
                () -> service.validateConfig(null));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testValidateBlankTemplateName() {
        RetryTemplateConfig config = new RetryTemplateConfig(
                "",
                3,
                BackoffStrategy.EXPONENTIAL,
                100L,
                500L,
                null,
                null,
                IdempotencyStrategy.AT_LEAST_ONCE,
                false,
                null,
                null,
                null
        );

        RetryTemplateException exception = assertThrows(RetryTemplateException.class,
                () -> service.validateConfig(config));
        assertEquals("INVALID_TEMPLATE_NAME", exception.getErrorCode());
    }

    @Test
    void testValidateNullTemplateName() {
        RetryTemplateConfig config = new RetryTemplateConfig(
                null,
                3,
                BackoffStrategy.EXPONENTIAL,
                100L,
                500L,
                null,
                null,
                IdempotencyStrategy.AT_LEAST_ONCE,
                false,
                null,
                null,
                null
        );

        RetryTemplateException exception = assertThrows(RetryTemplateException.class,
                () -> service.validateConfig(config));
        assertEquals("INVALID_TEMPLATE_NAME", exception.getErrorCode());
    }

    @Test
    void testValidateMaxAttemptsTooLow() {
        RetryTemplateConfig config = new RetryTemplateConfig(
                "test-template",
                0,
                BackoffStrategy.EXPONENTIAL,
                100L,
                500L,
                null,
                null,
                IdempotencyStrategy.AT_LEAST_ONCE,
                false,
                null,
                null,
                null
        );

        RetryTemplateException exception = assertThrows(RetryTemplateException.class,
                () -> service.validateConfig(config));
        assertEquals("INVALID_MAX_ATTEMPTS", exception.getErrorCode());
    }

    @Test
    void testValidateMaxAttemptsExceedsMax() {
        RetryTemplateConfig config = new RetryTemplateConfig(
                "test-template",
                RetryTemplateService.getMaxMaxAttempts() + 1,
                BackoffStrategy.EXPONENTIAL,
                100L,
                500L,
                null,
                null,
                IdempotencyStrategy.AT_LEAST_ONCE,
                false,
                null,
                null,
                null
        );

        RetryTemplateException exception = assertThrows(RetryTemplateException.class,
                () -> service.validateConfig(config));
        assertEquals("INVALID_MAX_ATTEMPTS", exception.getErrorCode());
    }

    @Test
    void testValidateNegativeInitialDelay() {
        RetryTemplateConfig config = new RetryTemplateConfig(
                "test-template",
                3,
                BackoffStrategy.EXPONENTIAL,
                -1L,
                500L,
                null,
                null,
                IdempotencyStrategy.AT_LEAST_ONCE,
                false,
                null,
                null,
                null
        );

        RetryTemplateException exception = assertThrows(RetryTemplateException.class,
                () -> service.validateConfig(config));
        assertEquals("INVALID_INITIAL_DELAY", exception.getErrorCode());
    }

    @Test
    void testValidateInitialDelayExceedsMax() {
        RetryTemplateConfig config = new RetryTemplateConfig(
                "test-template",
                3,
                BackoffStrategy.EXPONENTIAL,
                RetryTemplateService.getMaxInitialDelayMs() + 1,
                500L,
                null,
                null,
                IdempotencyStrategy.AT_LEAST_ONCE,
                false,
                null,
                null,
                null
        );

        RetryTemplateException exception = assertThrows(RetryTemplateException.class,
                () -> service.validateConfig(config));
        assertEquals("INVALID_INITIAL_DELAY", exception.getErrorCode());
    }

    @Test
    void testValidateZeroPerAttemptTimeout() {
        RetryTemplateConfig config = new RetryTemplateConfig(
                "test-template",
                3,
                BackoffStrategy.EXPONENTIAL,
                100L,
                500L,
                null,
                0L,
                IdempotencyStrategy.AT_LEAST_ONCE,
                false,
                null,
                null,
                null
        );

        RetryTemplateException exception = assertThrows(RetryTemplateException.class,
                () -> service.validateConfig(config));
        assertEquals("ZERO_TIMEOUT_NOT_ALLOWED", exception.getErrorCode());
    }

    @Test
    void testValidateNegativePerAttemptTimeout() {
        RetryTemplateConfig config = new RetryTemplateConfig(
                "test-template",
                3,
                BackoffStrategy.EXPONENTIAL,
                100L,
                500L,
                null,
                -1L,
                IdempotencyStrategy.AT_LEAST_ONCE,
                false,
                null,
                null,
                null
        );

        RetryTemplateException exception = assertThrows(RetryTemplateException.class,
                () -> service.validateConfig(config));
        assertEquals("ZERO_TIMEOUT_NOT_ALLOWED", exception.getErrorCode());
    }

    @Test
    void testValidateJitterRatioTooLow() {
        RetryTemplateConfig config = new RetryTemplateConfig(
                "test-template",
                3,
                BackoffStrategy.EXPONENTIAL,
                100L,
                500L,
                -0.1,
                null,
                IdempotencyStrategy.AT_LEAST_ONCE,
                false,
                null,
                null,
                null
        );

        RetryTemplateException exception = assertThrows(RetryTemplateException.class,
                () -> service.validateConfig(config));
        assertEquals("INVALID_JITTER_RATIO", exception.getErrorCode());
    }

    @Test
    void testValidateJitterRatioTooHigh() {
        RetryTemplateConfig config = new RetryTemplateConfig(
                "test-template",
                3,
                BackoffStrategy.EXPONENTIAL,
                100L,
                500L,
                RetryTemplateService.getMaxJitterRatio() + 0.1,
                null,
                IdempotencyStrategy.AT_LEAST_ONCE,
                false,
                null,
                null,
                null
        );

        RetryTemplateException exception = assertThrows(RetryTemplateException.class,
                () -> service.validateConfig(config));
        assertEquals("INVALID_JITTER_RATIO", exception.getErrorCode());
    }

    @Test
    void testValidateNegativeChainBudget() {
        RetryTemplateException exception = assertThrows(RetryTemplateException.class,
                () -> service.validateChainBudget(-1L));
        assertEquals("NEGATIVE_BUDGET_NOT_ALLOWED", exception.getErrorCode());
    }

    @Test
    void testValidConfigDoesNotThrow() {
        RetryTemplateConfig config = new RetryTemplateConfig(
                "test-template",
                3,
                BackoffStrategy.EXPONENTIAL,
                100L,
                500L,
                0.2,
                5000L,
                IdempotencyStrategy.AT_LEAST_ONCE,
                false,
                null,
                null,
                null
        );

        assertDoesNotThrow(() -> service.validateConfig(config));
    }

    @Test
    void testZeroInitialDelayAllowed() {
        RetryTemplateConfig config = new RetryTemplateConfig(
                "test-template",
                3,
                BackoffStrategy.EXPONENTIAL,
                0L,
                500L,
                null,
                null,
                IdempotencyStrategy.AT_LEAST_ONCE,
                false,
                null,
                null,
                null
        );

        assertDoesNotThrow(() -> service.validateConfig(config));
    }

    @Test
    void testZeroChainBudgetAllowed() {
        assertDoesNotThrow(() -> service.validateChainBudget(0L));
    }

    @Test
    void testConfigThreadSafeFlag() {
        RetryTemplateConfig config = new RetryTemplateConfig(
                "test-template",
                3,
                BackoffStrategy.EXPONENTIAL,
                100L,
                500L,
                null,
                null,
                IdempotencyStrategy.AT_LEAST_ONCE,
                false,
                null,
                null,
                null
        );

        assertTrue(config.isThreadSafe());
    }

    @Test
    void testContextSlotDepthMatchesMaxAttempts() {
        int maxAttempts = 5;
        RetryTemplateConfig config = new RetryTemplateConfig(
                "test-template",
                maxAttempts,
                BackoffStrategy.EXPONENTIAL,
                100L,
                500L,
                null,
                null,
                IdempotencyStrategy.AT_LEAST_ONCE,
                false,
                null,
                null,
                null
        );

        assertEquals(maxAttempts, config.getContextSlotDepth());
    }

    @Test
    void testRetryTemplateExceptionWithCause() {
        Throwable cause = new RuntimeException("Root cause");
        RetryTemplateException exception = new RetryTemplateException("ERROR_WITH_CAUSE", "Wrapped error", cause);

        assertEquals("ERROR_WITH_CAUSE", exception.getErrorCode());
        assertEquals("Wrapped error", exception.getMessage());
        assertEquals(cause, exception.getCause());
    }
}
