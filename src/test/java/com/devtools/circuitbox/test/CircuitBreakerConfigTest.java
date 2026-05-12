package com.devtools.circuitbox.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.devtools.circuitbox.CircuitBreakerConfig;
import com.devtools.circuitbox.CircuitBreakerException;
import com.devtools.circuitbox.CircuitBreakerService;
import com.devtools.circuitbox.FailureType;

class CircuitBreakerConfigTest {

    @Test
    void testValidConsecutiveFailuresConfig() {
        CircuitBreakerConfig config = new CircuitBreakerConfig(
                "valid-key",
                FailureType.CONSECUTIVE_FAILURES,
                10,
                null,
                5,
                3,
                60000L
        );

        CircuitBreakerService.validateConfig(config);

        assertEquals("valid-key", config.key());
        assertEquals(FailureType.CONSECUTIVE_FAILURES, config.failureType());
        assertEquals(10, config.windowSize());
        assertEquals(5, config.consecutiveFailureThreshold());
        assertEquals(3, config.halfOpenPermittedCount());
        assertEquals(60000L, config.waitDurationInOpenStateMs());
    }

    @Test
    void testValidFailureRateConfig() {
        CircuitBreakerConfig config = new CircuitBreakerConfig(
                "valid-rate-key",
                FailureType.FAILURE_RATE,
                100,
                0.7,
                null,
                2,
                30000L
        );

        CircuitBreakerService.validateConfig(config);

        assertEquals("valid-rate-key", config.key());
        assertEquals(FailureType.FAILURE_RATE, config.failureType());
        assertEquals(100, config.windowSize());
        assertEquals(0.7, config.failureRateThreshold(), 0.001);
        assertEquals(2, config.halfOpenPermittedCount());
        assertEquals(30000L, config.waitDurationInOpenStateMs());
    }

    @Test
    void testNullKey() {
        CircuitBreakerConfig config = new CircuitBreakerConfig(
                null,
                FailureType.CONSECUTIVE_FAILURES,
                10,
                null,
                5,
                3,
                60000L
        );

        CircuitBreakerException exception = assertThrows(CircuitBreakerException.class,
                () -> CircuitBreakerService.validateConfig(config));
        assertEquals("INVALID_KEY", exception.getErrorCode());
    }

    @Test
    void testBlankKey() {
        CircuitBreakerConfig config = new CircuitBreakerConfig(
                "   ",
                FailureType.CONSECUTIVE_FAILURES,
                10,
                null,
                5,
                3,
                60000L
        );

        CircuitBreakerException exception = assertThrows(CircuitBreakerException.class,
                () -> CircuitBreakerService.validateConfig(config));
        assertEquals("INVALID_KEY", exception.getErrorCode());
    }

    @Test
    void testKeyTooLong() {
        String longKey = "a".repeat(300);
        CircuitBreakerConfig config = new CircuitBreakerConfig(
                longKey,
                FailureType.CONSECUTIVE_FAILURES,
                10,
                null,
                5,
                3,
                60000L
        );

        CircuitBreakerException exception = assertThrows(CircuitBreakerException.class,
                () -> CircuitBreakerService.validateConfig(config));
        assertEquals("INVALID_KEY", exception.getErrorCode());
    }

    @Test
    void testNullFailureType() {
        CircuitBreakerConfig config = new CircuitBreakerConfig(
                "test",
                null,
                10,
                null,
                5,
                3,
                60000L
        );

        CircuitBreakerException exception = assertThrows(CircuitBreakerException.class,
                () -> CircuitBreakerService.validateConfig(config));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testInvalidWindowSize() {
        CircuitBreakerConfig config = new CircuitBreakerConfig(
                "test",
                FailureType.CONSECUTIVE_FAILURES,
                0,
                null,
                5,
                3,
                60000L
        );

        CircuitBreakerException exception = assertThrows(CircuitBreakerException.class,
                () -> CircuitBreakerService.validateConfig(config));
        assertEquals("INVALID_WINDOW_SIZE", exception.getErrorCode());
    }

    @Test
    void testWindowSizeTooLarge() {
        CircuitBreakerConfig config = new CircuitBreakerConfig(
                "test",
                FailureType.CONSECUTIVE_FAILURES,
                1001,
                null,
                5,
                3,
                60000L
        );

        CircuitBreakerException exception = assertThrows(CircuitBreakerException.class,
                () -> CircuitBreakerService.validateConfig(config));
        assertEquals("INVALID_WINDOW_SIZE", exception.getErrorCode());
    }

    @Test
    void testInvalidHalfOpenCount() {
        CircuitBreakerConfig config = new CircuitBreakerConfig(
                "test",
                FailureType.CONSECUTIVE_FAILURES,
                10,
                null,
                5,
                0,
                60000L
        );

        CircuitBreakerException exception = assertThrows(CircuitBreakerException.class,
                () -> CircuitBreakerService.validateConfig(config));
        assertEquals("INVALID_HALF_OPEN_COUNT", exception.getErrorCode());
    }

    @Test
    void testHalfOpenCountTooLarge() {
        CircuitBreakerConfig config = new CircuitBreakerConfig(
                "test",
                FailureType.CONSECUTIVE_FAILURES,
                10,
                null,
                5,
                101,
                60000L
        );

        CircuitBreakerException exception = assertThrows(CircuitBreakerException.class,
                () -> CircuitBreakerService.validateConfig(config));
        assertEquals("INVALID_HALF_OPEN_COUNT", exception.getErrorCode());
    }

    @Test
    void testInvalidWaitDuration() {
        CircuitBreakerConfig config = new CircuitBreakerConfig(
                "test",
                FailureType.CONSECUTIVE_FAILURES,
                10,
                null,
                5,
                3,
                0L
        );

        CircuitBreakerException exception = assertThrows(CircuitBreakerException.class,
                () -> CircuitBreakerService.validateConfig(config));
        assertEquals("INVALID_WAIT_DURATION", exception.getErrorCode());
    }

    @Test
    void testWaitDurationTooLong() {
        CircuitBreakerConfig config = new CircuitBreakerConfig(
                "test",
                FailureType.CONSECUTIVE_FAILURES,
                10,
                null,
                5,
                3,
                4_000_000L
        );

        CircuitBreakerException exception = assertThrows(CircuitBreakerException.class,
                () -> CircuitBreakerService.validateConfig(config));
        assertEquals("INVALID_WAIT_DURATION", exception.getErrorCode());
    }

    @Test
    void testConsecutiveConfigWithoutConsecutiveThreshold() {
        CircuitBreakerConfig config = new CircuitBreakerConfig(
                "test",
                FailureType.CONSECUTIVE_FAILURES,
                10,
                null,
                0,
                3,
                60000L
        );

        CircuitBreakerException exception = assertThrows(CircuitBreakerException.class,
                () -> CircuitBreakerService.validateConfig(config));
        assertEquals("INVALID_CONSECUTIVE_THRESHOLD", exception.getErrorCode());
    }

    @Test
    void testFailureRateConfigWithoutRate() {
        CircuitBreakerConfig config = new CircuitBreakerConfig(
                "test",
                FailureType.FAILURE_RATE,
                10,
                null,
                null,
                3,
                60000L
        );

        CircuitBreakerException exception = assertThrows(CircuitBreakerException.class,
                () -> CircuitBreakerService.validateConfig(config));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testInvalidFailureRateNegative() {
        CircuitBreakerConfig config = new CircuitBreakerConfig(
                "test",
                FailureType.FAILURE_RATE,
                10,
                0.0,
                null,
                3,
                60000L
        );

        CircuitBreakerException exception = assertThrows(CircuitBreakerException.class,
                () -> CircuitBreakerService.validateConfig(config));
        assertEquals("INVALID_FAILURE_RATE", exception.getErrorCode());
    }

    @Test
    void testInvalidFailureRateGreaterThanOne() {
        CircuitBreakerConfig config = new CircuitBreakerConfig(
                "test",
                FailureType.FAILURE_RATE,
                10,
                1.5,
                null,
                3,
                60000L
        );

        CircuitBreakerException exception = assertThrows(CircuitBreakerException.class,
                () -> CircuitBreakerService.validateConfig(config));
        assertEquals("INVALID_FAILURE_RATE", exception.getErrorCode());
    }
}
