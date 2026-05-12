package com.devtools.backoff.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.backoff.BackoffJitterType;
import com.devtools.backoff.BackoffRequest;
import com.devtools.backoff.BackoffResult;
import com.devtools.backoff.BackoffService;
import com.devtools.backoff.BackoffTimeUnit;

class BackoffServiceSuccessTest {

    private BackoffService service;

    @BeforeEach
    void setUp() {
        service = new BackoffService();
    }

    @Test
    void testNoJitterBasicSequence() {
        BackoffRequest request = new BackoffRequest(
                100L,
                2L,
                500L,
                5,
                BackoffTimeUnit.MILLISECONDS,
                BackoffJitterType.NONE,
                null,
                null
        );

        BackoffResult result = service.generate(request);

        assertNotNull(result);
        assertEquals(100L, result.initialDelay());
        assertEquals(2L, result.multiplier());
        assertEquals(500L, result.maxDelay());
        assertEquals(5, result.maxSteps());
        assertEquals(BackoffTimeUnit.MILLISECONDS, result.timeUnit());
        assertEquals(BackoffJitterType.NONE, result.jitterType());

        List<Long> intervals = result.intervals();
        assertEquals(4, intervals.size());
        assertEquals(100L, intervals.get(0));
        assertEquals(200L, intervals.get(1));
        assertEquals(400L, intervals.get(2));
        assertEquals(500L, intervals.get(3));
        assertTrue(result.truncated());
    }

    @Test
    void testNoJitterNoCap() {
        BackoffRequest request = new BackoffRequest(
                100L,
                2L,
                null,
                4,
                BackoffTimeUnit.MILLISECONDS,
                BackoffJitterType.NONE,
                null,
                null
        );

        BackoffResult result = service.generate(request);

        assertNotNull(result);
        assertNull(result.maxDelay());
        assertFalse(result.truncated());

        List<Long> intervals = result.intervals();
        assertEquals(4, intervals.size());
        assertEquals(100L, intervals.get(0));
        assertEquals(200L, intervals.get(1));
        assertEquals(400L, intervals.get(2));
        assertEquals(800L, intervals.get(3));
    }

    @Test
    void testMultiplierOne() {
        BackoffRequest request = new BackoffRequest(
                100L,
                1L,
                500L,
                5,
                BackoffTimeUnit.MILLISECONDS,
                BackoffJitterType.NONE,
                null,
                null
        );

        BackoffResult result = service.generate(request);

        List<Long> intervals = result.intervals();
        assertEquals(5, intervals.size());
        for (Long interval : intervals) {
            assertEquals(100L, interval);
        }
        assertFalse(result.truncated());
    }

    @Test
    void testFixedJitterWithSeed() {
        BackoffRequest request = new BackoffRequest(
                100L,
                2L,
                800L,
                4,
                BackoffTimeUnit.MILLISECONDS,
                BackoffJitterType.FIXED,
                0.5,
                42L
        );

        BackoffResult result = service.generate(request);

        assertNotNull(result);
        assertEquals(BackoffJitterType.FIXED, result.jitterType());
        assertEquals(0.5, result.jitterMagnitude());
        assertEquals(42L, result.jitterSeed());

        List<Long> intervals = result.intervals();
        assertEquals(4, intervals.size());

        for (int i = 0; i < intervals.size(); i++) {
            long base = 100L * (1L << i);
            long jittered = intervals.get(i);
            assertTrue(jittered >= base, "Jittered value " + jittered + " should be >= base " + base);
            assertTrue(jittered <= (long) (base * 1.5),
                    "Jittered value " + jittered + " should be <= base * 1.5 " + (long) (base * 1.5));
        }
    }

    @Test
    void testFullJitterWithSeed() {
        BackoffRequest request = new BackoffRequest(
                100L,
                2L,
                800L,
                4,
                BackoffTimeUnit.MILLISECONDS,
                BackoffJitterType.FULL,
                0.5,
                42L
        );

        BackoffResult result = service.generate(request);

        assertNotNull(result);
        assertEquals(BackoffJitterType.FULL, result.jitterType());

        List<Long> intervals = result.intervals();
        assertEquals(4, intervals.size());

        for (int i = 0; i < intervals.size(); i++) {
            long base = 100L * (1L << i);
            long jittered = intervals.get(i);
            assertTrue(jittered >= 0L, "Full jitter value " + jittered + " should be >= 0");
            assertTrue(jittered < base, "Full jitter value " + jittered + " should be < base " + base);
        }
    }

    @Test
    void testNanosecondTimeUnit() {
        BackoffRequest request = new BackoffRequest(
                1_000_000L,
                3L,
                10_000_000L,
                4,
                BackoffTimeUnit.NANOSECONDS,
                BackoffJitterType.NONE,
                null,
                null
        );

        BackoffResult result = service.generate(request);

        assertEquals(BackoffTimeUnit.NANOSECONDS, result.timeUnit());
        List<Long> intervals = result.intervals();
        assertEquals(4, intervals.size());
        assertEquals(1_000_000L, intervals.get(0));
        assertEquals(3_000_000L, intervals.get(1));
        assertEquals(9_000_000L, intervals.get(2));
        assertEquals(10_000_000L, intervals.get(3));
        assertTrue(result.truncated());
    }

    @Test
    void testInitialDelayEqualToMaxDelay() {
        BackoffRequest request = new BackoffRequest(
                500L,
                2L,
                500L,
                5,
                BackoffTimeUnit.MILLISECONDS,
                BackoffJitterType.NONE,
                null,
                null
        );

        BackoffResult result = service.generate(request);

        List<Long> intervals = result.intervals();
        assertEquals(1, intervals.size());
        assertEquals(500L, intervals.get(0));
        assertTrue(result.truncated());
    }
}
