package com.devtools.backoff.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.backoff.BackoffException;
import com.devtools.backoff.BackoffJitterType;
import com.devtools.backoff.BackoffRequest;
import com.devtools.backoff.BackoffService;
import com.devtools.backoff.BackoffTimeUnit;

class BackoffServiceErrorTest {

    private BackoffService service;

    @BeforeEach
    void setUp() {
        service = new BackoffService();
    }

    @Test
    void testNullRequest() {
        BackoffException e = assertThrows(BackoffException.class, () -> service.generate(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testNullInitialDelay() {
        BackoffRequest request = new BackoffRequest(
                null,
                2L,
                500L,
                5,
                BackoffTimeUnit.MILLISECONDS,
                BackoffJitterType.NONE,
                null,
                null
        );

        BackoffException e = assertThrows(BackoffException.class, () -> service.generate(request));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testNullMultiplier() {
        BackoffRequest request = new BackoffRequest(
                100L,
                null,
                500L,
                5,
                BackoffTimeUnit.MILLISECONDS,
                BackoffJitterType.NONE,
                null,
                null
        );

        BackoffException e = assertThrows(BackoffException.class, () -> service.generate(request));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testNullMaxSteps() {
        BackoffRequest request = new BackoffRequest(
                100L,
                2L,
                500L,
                null,
                BackoffTimeUnit.MILLISECONDS,
                BackoffJitterType.NONE,
                null,
                null
        );

        BackoffException e = assertThrows(BackoffException.class, () -> service.generate(request));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testZeroInitialDelay() {
        BackoffRequest request = new BackoffRequest(
                0L,
                2L,
                500L,
                5,
                BackoffTimeUnit.MILLISECONDS,
                BackoffJitterType.NONE,
                null,
                null
        );

        BackoffException e = assertThrows(BackoffException.class, () -> service.generate(request));
        assertEquals("INVALID_INITIAL_DELAY", e.getErrorCode());
    }

    @Test
    void testNegativeInitialDelay() {
        BackoffRequest request = new BackoffRequest(
                -100L,
                2L,
                500L,
                5,
                BackoffTimeUnit.MILLISECONDS,
                BackoffJitterType.NONE,
                null,
                null
        );

        BackoffException e = assertThrows(BackoffException.class, () -> service.generate(request));
        assertEquals("INVALID_INITIAL_DELAY", e.getErrorCode());
    }

    @Test
    void testInitialDelayExceedsMax() {
        long tooLarge = BackoffService.getMaxInitialDelay() + 1L;
        BackoffRequest request = new BackoffRequest(
                tooLarge,
                2L,
                tooLarge * 2,
                5,
                BackoffTimeUnit.MILLISECONDS,
                BackoffJitterType.NONE,
                null,
                null
        );

        BackoffException e = assertThrows(BackoffException.class, () -> service.generate(request));
        assertEquals("INVALID_INITIAL_DELAY", e.getErrorCode());
    }

    @Test
    void testMultiplierLessThanOne() {
        BackoffRequest request = new BackoffRequest(
                100L,
                0L,
                500L,
                5,
                BackoffTimeUnit.MILLISECONDS,
                BackoffJitterType.NONE,
                null,
                null
        );

        BackoffException e = assertThrows(BackoffException.class, () -> service.generate(request));
        assertEquals("INVALID_MULTIPLIER", e.getErrorCode());
    }

    @Test
    void testNegativeMultiplier() {
        BackoffRequest request = new BackoffRequest(
                100L,
                -2L,
                500L,
                5,
                BackoffTimeUnit.MILLISECONDS,
                BackoffJitterType.NONE,
                null,
                null
        );

        BackoffException e = assertThrows(BackoffException.class, () -> service.generate(request));
        assertEquals("INVALID_MULTIPLIER", e.getErrorCode());
    }

    @Test
    void testMultiplierExceedsMax() {
        long tooLarge = BackoffService.getMaxMultiplier() + 1L;
        BackoffRequest request = new BackoffRequest(
                100L,
                tooLarge,
                1000L,
                5,
                BackoffTimeUnit.MILLISECONDS,
                BackoffJitterType.NONE,
                null,
                null
        );

        BackoffException e = assertThrows(BackoffException.class, () -> service.generate(request));
        assertEquals("INVALID_MULTIPLIER", e.getErrorCode());
    }

    @Test
    void testZeroMaxDelay() {
        BackoffRequest request = new BackoffRequest(
                100L,
                2L,
                0L,
                5,
                BackoffTimeUnit.MILLISECONDS,
                BackoffJitterType.NONE,
                null,
                null
        );

        BackoffException e = assertThrows(BackoffException.class, () -> service.generate(request));
        assertEquals("INVALID_MAX_DELAY", e.getErrorCode());
    }

    @Test
    void testNegativeMaxDelay() {
        BackoffRequest request = new BackoffRequest(
                100L,
                2L,
                -500L,
                5,
                BackoffTimeUnit.MILLISECONDS,
                BackoffJitterType.NONE,
                null,
                null
        );

        BackoffException e = assertThrows(BackoffException.class, () -> service.generate(request));
        assertEquals("INVALID_MAX_DELAY", e.getErrorCode());
    }

    @Test
    void testZeroMaxSteps() {
        BackoffRequest request = new BackoffRequest(
                100L,
                2L,
                500L,
                0,
                BackoffTimeUnit.MILLISECONDS,
                BackoffJitterType.NONE,
                null,
                null
        );

        BackoffException e = assertThrows(BackoffException.class, () -> service.generate(request));
        assertEquals("INVALID_MAX_STEPS", e.getErrorCode());
    }

    @Test
    void testNegativeMaxSteps() {
        BackoffRequest request = new BackoffRequest(
                100L,
                2L,
                500L,
                -5,
                BackoffTimeUnit.MILLISECONDS,
                BackoffJitterType.NONE,
                null,
                null
        );

        BackoffException e = assertThrows(BackoffException.class, () -> service.generate(request));
        assertEquals("INVALID_MAX_STEPS", e.getErrorCode());
    }

    @Test
    void testMaxStepsExceedsLimit() {
        int tooLarge = BackoffService.getMaxSteps() + 1;
        BackoffRequest request = new BackoffRequest(
                100L,
                2L,
                1000L,
                tooLarge,
                BackoffTimeUnit.MILLISECONDS,
                BackoffJitterType.NONE,
                null,
                null
        );

        BackoffException e = assertThrows(BackoffException.class, () -> service.generate(request));
        assertEquals("INVALID_MAX_STEPS", e.getErrorCode());
    }

    @Test
    void testFixedJitterWithoutMagnitude() {
        BackoffRequest request = new BackoffRequest(
                100L,
                2L,
                500L,
                5,
                BackoffTimeUnit.MILLISECONDS,
                BackoffJitterType.FIXED,
                null,
                null
        );

        BackoffException e = assertThrows(BackoffException.class, () -> service.generate(request));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testFullJitterWithoutMagnitude() {
        BackoffRequest request = new BackoffRequest(
                100L,
                2L,
                500L,
                5,
                BackoffTimeUnit.MILLISECONDS,
                BackoffJitterType.FULL,
                null,
                null
        );

        BackoffException e = assertThrows(BackoffException.class, () -> service.generate(request));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testNegativeJitterMagnitude() {
        BackoffRequest request = new BackoffRequest(
                100L,
                2L,
                500L,
                5,
                BackoffTimeUnit.MILLISECONDS,
                BackoffJitterType.FIXED,
                -0.1,
                null
        );

        BackoffException e = assertThrows(BackoffException.class, () -> service.generate(request));
        assertEquals("INVALID_JITTER_MAGNITUDE", e.getErrorCode());
    }

    @Test
    void testJitterMagnitudeExceedsOne() {
        BackoffRequest request = new BackoffRequest(
                100L,
                2L,
                500L,
                5,
                BackoffTimeUnit.MILLISECONDS,
                BackoffJitterType.FIXED,
                1.5,
                null
        );

        BackoffException e = assertThrows(BackoffException.class, () -> service.generate(request));
        assertEquals("INVALID_JITTER_MAGNITUDE", e.getErrorCode());
    }

    @Test
    void testMultiplicationOverflow() {
        long initialDelay = 1_000_000_000L;
        long multiplier = 10L;
        BackoffRequest request = new BackoffRequest(
                initialDelay,
                multiplier,
                null,
                20,
                BackoffTimeUnit.MILLISECONDS,
                BackoffJitterType.NONE,
                null,
                null
        );

        BackoffException e = assertThrows(BackoffException.class, () -> service.generate(request));
        assertEquals("MULTIPLICATION_OVERFLOW", e.getErrorCode());
    }
}
