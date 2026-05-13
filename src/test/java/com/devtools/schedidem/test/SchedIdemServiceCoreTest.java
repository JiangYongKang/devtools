package com.devtools.schedidem.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.schedidem.SchedIdemConfig;
import com.devtools.schedidem.SchedIdemRequest;
import com.devtools.schedidem.SchedIdemResult;
import com.devtools.schedidem.SchedIdemService;
import com.devtools.schedidem.clock.AdjustableClockProvider;
import com.devtools.schedidem.lease.InMemoryLeaseStore;
import com.devtools.schedidem.lease.LeaseStore;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.UUID;

class SchedIdemServiceCoreTest {

    private LeaseStore leaseStore;
    private AdjustableClockProvider clockProvider;
    private SchedIdemService service1;
    private SchedIdemService service2;
    private ZoneId zoneId;

    @BeforeEach
    void setUp() {
        leaseStore = new InMemoryLeaseStore();
        zoneId = ZoneId.of("UTC");
        Instant now = Instant.parse("2025-01-01T12:00:00Z");
        clockProvider = AdjustableClockProvider.of(now, zoneId);
        service1 = new SchedIdemService(leaseStore, clockProvider, UUID.randomUUID().toString());
        service2 = new SchedIdemService(leaseStore, clockProvider, UUID.randomUUID().toString());
    }

    @Test
    void testShouldFireSuccessfully() {
        Instant triggerTime = Instant.parse("2025-01-01T12:00:00Z");
        clockProvider.setInstant(triggerTime);

        SchedIdemRequest request = new SchedIdemRequest(
                "daily-job",
                "0 12 * * ?",
                "v1",
                "salt-123",
                60,
                30,
                "UTC",
                null
        );

        SchedIdemResult result = service1.evaluate(request);

        assertNotNull(result);
        assertTrue(result.shouldFire());
        assertFalse(result.isMissed());
        assertFalse(result.hasConflict());
        assertEquals(SchedIdemResult.STATE_OK, result.triggerState());
        assertNotNull(result.hintSummary());
        assertTrue(result.hintSummary().contains("[OK]"));
    }

    @Test
    void testDuplicateAcquisitionReturnsDuplicate() {
        Instant triggerTime = Instant.parse("2025-01-01T12:00:00Z");
        clockProvider.setInstant(triggerTime);

        SchedIdemRequest request = new SchedIdemRequest(
                "hourly-job",
                "0 * * * ?",
                "v1",
                "salt-456",
                60,
                0,
                "UTC",
                null
        );

        SchedIdemResult first = service1.evaluate(request);
        assertTrue(first.shouldFire());
        assertEquals(SchedIdemResult.STATE_OK, first.triggerState());

        SchedIdemResult second = service1.evaluate(request);
        assertFalse(second.shouldFire());
        assertEquals(SchedIdemResult.STATE_DUPLICATE, second.triggerState());
        assertTrue(second.hintSummary().contains("[DUPLICATE]"));
    }

    @Test
    void testConcurrentInstancesConflict() {
        Instant triggerTime = Instant.parse("2025-01-01T12:00:00Z");
        clockProvider.setInstant(triggerTime);

        SchedIdemRequest request = new SchedIdemRequest(
                "concurrent-job",
                "0 12 * * ?",
                "v1",
                "salt-concurrent",
                120,
                60,
                "UTC",
                null
        );

        SchedIdemResult first = service1.evaluate(request);
        assertTrue(first.shouldFire());
        assertFalse(first.hasConflict());
        assertEquals(SchedIdemResult.STATE_OK, first.triggerState());

        SchedIdemResult second = service2.evaluate(request);
        assertFalse(second.shouldFire());
        assertTrue(second.hasConflict());
        assertEquals(SchedIdemResult.STATE_CONFLICT, second.triggerState());
        assertTrue(second.hintSummary().contains("[CONFLICT]"));
    }

    @Test
    void testMissedTrigger() {
        Instant triggerTime = Instant.parse("2025-01-01T12:00:00Z");
        clockProvider.setInstant(triggerTime);

        SchedIdemRequest request = new SchedIdemRequest(
                "missed-job",
                "0 12 * * ?",
                "v1",
                "salt-missed",
                30,
                10,
                "UTC",
                null
        );

        Instant afterMissCutoff = triggerTime.plusSeconds(50);
        clockProvider.setInstant(afterMissCutoff);

        SchedIdemResult result = service1.evaluate(request);

        assertFalse(result.shouldFire());
        assertTrue(result.isMissed());
        assertFalse(result.hasConflict());
        assertEquals(SchedIdemResult.STATE_MISSED, result.triggerState());
        assertTrue(result.hintSummary().contains("[MISSED]"));
    }

    @Test
    void testBeforeWindowShouldNotFire() {
        Instant beforeTrigger = Instant.parse("2025-01-01T11:59:00Z");
        clockProvider.setInstant(beforeTrigger);

        SchedIdemRequest request = new SchedIdemRequest(
                "pending-job",
                "0 12 * * ?",
                "v1",
                "salt-pending",
                60,
                0,
                "UTC",
                null
        );

        SchedIdemResult result = service1.evaluate(request);

        assertFalse(result.shouldFire());
        assertFalse(result.isMissed());
        assertFalse(result.hasConflict());
        assertTrue(result.hintSummary().contains("[PENDING]"));
    }

    @Test
    void testWindowExpiresAllowsNextTrigger() {
        Instant triggerTime = Instant.parse("2025-01-01T12:00:00Z");
        clockProvider.setInstant(triggerTime);

        SchedIdemRequest request = new SchedIdemRequest(
                "expire-job",
                "0 * * * ?",
                "v1",
                "salt-expire",
                30,
                0,
                "UTC",
                null
        );

        SchedIdemResult first = service1.evaluate(request);
        assertTrue(first.shouldFire());

        clockProvider.advanceSeconds(35);

        SchedIdemResult next = service1.evaluate(request);
        assertFalse(next.shouldFire());
        assertTrue(next.isMissed());
    }

    @Test
    void testDifferentIdemSaltAllowsDifferentTrigger() {
        Instant triggerTime = Instant.parse("2025-01-01T12:00:00Z");
        clockProvider.setInstant(triggerTime);

        SchedIdemRequest request1 = new SchedIdemRequest(
                "multi-salt-job",
                "0 12 * * ?",
                "v1",
                "salt-a",
                60,
                0,
                "UTC",
                null
        );

        SchedIdemRequest request2 = new SchedIdemRequest(
                "multi-salt-job",
                "0 12 * * ?",
                "v1",
                "salt-b",
                60,
                0,
                "UTC",
                null
        );

        SchedIdemResult result1 = service1.evaluate(request1);
        assertTrue(result1.shouldFire());

        SchedIdemResult result2 = service1.evaluate(request2);
        assertTrue(result2.shouldFire());
    }

    @Test
    void testDifferentExpressionVersionAllowsDifferentTrigger() {
        Instant triggerTime = Instant.parse("2025-01-01T12:00:00Z");
        clockProvider.setInstant(triggerTime);

        SchedIdemRequest request1 = new SchedIdemRequest(
                "version-job",
                "0 12 * * ?",
                "v1",
                "same-salt",
                60,
                0,
                "UTC",
                null
        );

        SchedIdemRequest request2 = new SchedIdemRequest(
                "version-job",
                "0 12 * * ?",
                "v2",
                "same-salt",
                60,
                0,
                "UTC",
                null
        );

        SchedIdemResult result1 = service1.evaluate(request1);
        assertTrue(result1.shouldFire());

        SchedIdemResult result2 = service1.evaluate(request2);
        assertTrue(result2.shouldFire());
    }

    @Test
    void testHistoryRecorded() {
        Instant triggerTime = Instant.parse("2025-01-01T12:00:00Z");
        clockProvider.setInstant(triggerTime);

        SchedIdemRequest request = new SchedIdemRequest(
                "history-job",
                "0 * * * ?",
                "v1",
                "salt-history",
                1,
                0,
                "UTC",
                null
        );

        SchedIdemResult result1 = service1.evaluate(request);
        assertTrue(result1.shouldFire());
        assertNotNull(result1.history());
        assertTrue(result1.history().size() >= 1);

        clockProvider.advanceSeconds(2);
        Instant nextTrigger = triggerTime.plusSeconds(3600);
        clockProvider.setInstant(nextTrigger);

        SchedIdemResult result2 = service1.evaluate(request);
        assertTrue(result2.shouldFire());
        assertTrue(result2.history().size() >= 2);
    }
}
