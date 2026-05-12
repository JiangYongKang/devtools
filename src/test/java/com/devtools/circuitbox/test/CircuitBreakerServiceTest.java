package com.devtools.circuitbox.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.circuitbox.CircuitBreaker;
import com.devtools.circuitbox.CircuitBreakerConfig;
import com.devtools.circuitbox.CircuitBreakerState;
import com.devtools.circuitbox.FailureType;

class CircuitBreakerServiceTest {

    @Test
    void testConsecutiveFailuresTriggerOpen() {
        CircuitBreakerConfig config = new CircuitBreakerConfig(
                "test-consecutive",
                FailureType.CONSECUTIVE_FAILURES,
                10,
                null,
                3,
                1,
                1000L
        );

        CircuitBreaker breaker = new CircuitBreaker(config);

        assertEquals(CircuitBreakerState.CLOSED, breaker.getState());
        assertTrue(breaker.isPermitted());

        breaker.onFailure();
        assertEquals(1, breaker.getConsecutiveFailures());
        assertEquals(CircuitBreakerState.CLOSED, breaker.getState());

        breaker.onFailure();
        assertEquals(2, breaker.getConsecutiveFailures());
        assertEquals(CircuitBreakerState.CLOSED, breaker.getState());

        breaker.onFailure();
        assertEquals(3, breaker.getConsecutiveFailures());
        assertEquals(CircuitBreakerState.OPEN, breaker.getState());
    }

    @Test
    void testClosedStateAllowsRequests() {
        CircuitBreakerConfig config = new CircuitBreakerConfig(
                "test-closed",
                FailureType.CONSECUTIVE_FAILURES,
                10,
                null,
                5,
                1,
                1000L
        );

        CircuitBreaker breaker = new CircuitBreaker(config);

        assertEquals(CircuitBreakerState.CLOSED, breaker.getState());
        for (int i = 0; i < 100; i++) {
            assertTrue(breaker.isPermitted());
        }
    }

    @Test
    void testOpenStateRejectsRequests() {
        CircuitBreakerConfig config = new CircuitBreakerConfig(
                "test-open",
                FailureType.CONSECUTIVE_FAILURES,
                10,
                null,
                1,
                1,
                60000L
        );

        CircuitBreaker breaker = new CircuitBreaker(config);
        assertTrue(breaker.isPermitted());
        breaker.onFailure();

        assertEquals(CircuitBreakerState.OPEN, breaker.getState());
        for (int i = 0; i < 100; i++) {
            assertFalse(breaker.isPermitted());
        }
    }

    @Test
    void testHalfOpenAllowsOnlyPermittedCount() {
        CircuitBreakerConfig config = new CircuitBreakerConfig(
                "test-half-open",
                FailureType.CONSECUTIVE_FAILURES,
                10,
                null,
                1,
                3,
                1L
        );

        CircuitBreaker breaker = new CircuitBreaker(config);
        assertTrue(breaker.isPermitted());
        breaker.onFailure();
        assertEquals(CircuitBreakerState.OPEN, breaker.getState());

        try {
            Thread.sleep(10);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        assertEquals(CircuitBreakerState.OPEN, breaker.getState());
        assertTrue(breaker.isPermitted());
        assertEquals(CircuitBreakerState.HALF_OPEN, breaker.getState());

        assertTrue(breaker.isPermitted());
        assertTrue(breaker.isPermitted());
        assertFalse(breaker.isPermitted());
    }

    @Test
    void testHalfOpenSuccessTransitionsToClosed() {
        CircuitBreakerConfig config = new CircuitBreakerConfig(
                "test-half-open-success",
                FailureType.CONSECUTIVE_FAILURES,
                10,
                null,
                1,
                2,
                1L
        );

        CircuitBreaker breaker = new CircuitBreaker(config);
        assertTrue(breaker.isPermitted());
        breaker.onFailure();
        assertEquals(CircuitBreakerState.OPEN, breaker.getState());

        try {
            Thread.sleep(10);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        assertTrue(breaker.isPermitted());
        assertTrue(breaker.isPermitted());

        breaker.onSuccess();
        assertEquals(CircuitBreakerState.HALF_OPEN, breaker.getState());

        breaker.onSuccess();
        assertEquals(CircuitBreakerState.CLOSED, breaker.getState());
    }

    @Test
    void testHalfOpenFailureTransitionsToOpen() {
        CircuitBreakerConfig config = new CircuitBreakerConfig(
                "test-half-open-failure",
                FailureType.CONSECUTIVE_FAILURES,
                10,
                null,
                1,
                2,
                1L
        );

        CircuitBreaker breaker = new CircuitBreaker(config);
        assertTrue(breaker.isPermitted());
        breaker.onFailure();
        assertEquals(CircuitBreakerState.OPEN, breaker.getState());

        try {
            Thread.sleep(10);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        assertTrue(breaker.isPermitted());
        assertTrue(breaker.isPermitted());

        breaker.onFailure();
        assertEquals(CircuitBreakerState.OPEN, breaker.getState());
    }

    @Test
    void testFailureRateThreshold() {
        CircuitBreakerConfig config = new CircuitBreakerConfig(
                "test-failure-rate",
                FailureType.FAILURE_RATE,
                10,
                0.5,
                null,
                1,
                1000L
        );

        CircuitBreaker breaker = new CircuitBreaker(config);

        for (int i = 0; i < 5; i++) {
            breaker.isPermitted();
            breaker.onFailure();
        }

        assertEquals(CircuitBreakerState.CLOSED, breaker.getState());

        for (int i = 0; i < 5; i++) {
            breaker.isPermitted();
            breaker.onSuccess();
        }

        assertEquals(CircuitBreakerState.CLOSED, breaker.getState());
        assertEquals(10, breaker.getWindowTotalRequests());
        assertEquals(5, breaker.getWindowFailureRequests());

        breaker.isPermitted();
        breaker.onFailure();
        assertEquals(1, breaker.getWindowTotalRequests());
        assertEquals(CircuitBreakerState.CLOSED, breaker.getState());
    }

    @Test
    void testReset() {
        CircuitBreakerConfig config = new CircuitBreakerConfig(
                "test-reset",
                FailureType.CONSECUTIVE_FAILURES,
                10,
                null,
                2,
                1,
                60000L
        );

        CircuitBreaker breaker = new CircuitBreaker(config);
        breaker.onFailure();
        breaker.onFailure();
        assertEquals(CircuitBreakerState.OPEN, breaker.getState());

        breaker.reset();
        assertEquals(CircuitBreakerState.CLOSED, breaker.getState());
        assertEquals(0, breaker.getConsecutiveFailures());
        assertTrue(breaker.isPermitted());
    }

    @Test
    void testSuccessResetsConsecutiveFailures() {
        CircuitBreakerConfig config = new CircuitBreakerConfig(
                "test-reset-consecutive",
                FailureType.CONSECUTIVE_FAILURES,
                10,
                null,
                5,
                1,
                1000L
        );

        CircuitBreaker breaker = new CircuitBreaker(config);

        breaker.onFailure();
        breaker.onFailure();
        breaker.onFailure();
        assertEquals(3, breaker.getConsecutiveFailures());

        breaker.onSuccess();
        assertEquals(0, breaker.getConsecutiveFailures());
        assertEquals(CircuitBreakerState.CLOSED, breaker.getState());
    }
}
