package com.devtools.ratelimit.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.ratelimit.ClockSource;
import com.devtools.ratelimit.RateLimitAlgorithm;
import com.devtools.ratelimit.RateLimitRequest;
import com.devtools.ratelimit.RateLimitResult;
import com.devtools.ratelimit.RateLimitService;
import com.devtools.ratelimit.RateLimitStore;

class RateLimitServiceSuccessTest {

    static class FixedClockSource implements ClockSource {
        private long currentTimeMillis;

        public FixedClockSource(long initialTimeMillis) {
            this.currentTimeMillis = initialTimeMillis;
        }

        @Override
        public long millis() {
            return currentTimeMillis;
        }

        public void advance(long millis) {
            this.currentTimeMillis += millis;
        }
    }

    private RateLimitService service;
    private RateLimitStore store;
    private FixedClockSource clockSource;

    @BeforeEach
    void setUp() {
        store = new RateLimitStore();
        clockSource = new FixedClockSource(1_700_000_000_000L);
        service = new RateLimitService(store, clockSource);
    }

    @Test
    void testWithinLimitAllowsRequest() {
        RateLimitRequest request = new RateLimitRequest(
                "user-123",
                RateLimitAlgorithm.SLIDING_WINDOW,
                60L,
                100L,
                10L,
                1L
        );

        RateLimitResult result = service.acquire(request);

        assertTrue(result.allowed());
        assertEquals("user-123", result.identifier());
        assertEquals(99L, result.remainingLimit());
        assertEquals(60L, result.windowSizeSeconds());
        assertEquals(100L, result.limitPerWindow());
        assertEquals(1L, result.usedInWindow());
        assertEquals(9L, result.burstRemaining());
    }

    @Test
    void testMultipleRequestsWithinLimit() {
        RateLimitRequest request = new RateLimitRequest(
                "user-456",
                RateLimitAlgorithm.SLIDING_WINDOW,
                60L,
                100L,
                50L,
                1L
        );

        for (int i = 0; i < 50; i++) {
            RateLimitResult result = service.acquire(request);
            assertTrue(result.allowed());
            assertEquals(100L - i - 1, result.remainingLimit());
        }
    }

    @Test
    void testWindowResetAfterTimePasses() {
        String identifier = "user-reset";
        RateLimitRequest request = new RateLimitRequest(
                identifier,
                RateLimitAlgorithm.SLIDING_WINDOW,
                2L,
                3L,
                3L,
                1L
        );

        for (int i = 0; i < 3; i++) {
            RateLimitResult result = service.acquire(request);
            assertTrue(result.allowed());
        }

        RateLimitResult before = service.acquire(request);
        assertFalse(before.allowed());

        clockSource.advance(3000L);

        RateLimitResult after = service.acquire(request);
        assertTrue(after.allowed());
        assertEquals(2L, after.remainingLimit());
    }

    @Test
    void testBurstCapacityEnforced() {
        RateLimitRequest request = new RateLimitRequest(
                "user-burst",
                RateLimitAlgorithm.SLIDING_WINDOW,
                60L,
                100L,
                5L,
                1L
        );

        for (int i = 0; i < 5; i++) {
            RateLimitResult result = service.acquire(request);
            assertTrue(result.allowed());
            assertEquals(5L - i - 1, result.burstRemaining());
        }

        RateLimitResult result = service.acquire(request);
        assertFalse(result.allowed());
    }

    @Test
    void testIdentifierIsolation() {
        RateLimitRequest request1 = new RateLimitRequest(
                "user-isolated-1",
                RateLimitAlgorithm.SLIDING_WINDOW,
                60L,
                5L,
                5L,
                1L
        );
        RateLimitRequest request2 = new RateLimitRequest(
                "user-isolated-2",
                RateLimitAlgorithm.SLIDING_WINDOW,
                60L,
                5L,
                5L,
                1L
        );

        for (int i = 0; i < 5; i++) {
            assertTrue(service.acquire(request1).allowed());
        }

        assertFalse(service.acquire(request1).allowed());
        assertTrue(service.acquire(request2).allowed());
    }

    @Test
    void testRequestCountGreaterThanOne() {
        RateLimitRequest request = new RateLimitRequest(
                "user-batch-count",
                RateLimitAlgorithm.SLIDING_WINDOW,
                60L,
                100L,
                100L,
                5L
        );

        RateLimitResult result = service.acquire(request);
        assertTrue(result.allowed());
        assertEquals(95L, result.remainingLimit());
        assertEquals(5L, result.usedInWindow());
        assertEquals(95L, result.burstRemaining());
    }
}
