package com.devtools.schedidem.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.schedidem.SchedIdemConfig;
import com.devtools.schedidem.SchedIdemException;
import com.devtools.schedidem.SchedIdemRequest;
import com.devtools.schedidem.SchedIdemService;
import com.devtools.schedidem.clock.AdjustableClockProvider;
import com.devtools.schedidem.lease.InMemoryLeaseStore;

import java.time.Instant;
import java.time.ZoneId;

class SchedIdemServiceErrorTest {

    private InMemoryLeaseStore leaseStore;
    private AdjustableClockProvider clockProvider;
    private SchedIdemService service;
    private ZoneId zoneId;

    @BeforeEach
    void setUp() {
        leaseStore = new InMemoryLeaseStore();
        zoneId = ZoneId.of("UTC");
        Instant now = Instant.parse("2025-01-01T12:00:00Z");
        clockProvider = AdjustableClockProvider.of(now, zoneId);
        service = new SchedIdemService(leaseStore, clockProvider, "test-instance");
    }

    @Test
    void testNullRequestThrowsException() {
        SchedIdemException e = assertThrows(SchedIdemException.class, () -> service.evaluate(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testNullTriggerKeyThrowsException() {
        SchedIdemRequest request = new SchedIdemRequest(
                null, "0 12 * * ?", "v1", "salt", 60, 0, "UTC", null
        );
        SchedIdemException e = assertThrows(SchedIdemException.class, () -> service.evaluate(request));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testBlankTriggerKeyThrowsException() {
        SchedIdemRequest request = new SchedIdemRequest(
                "   ", "0 12 * * ?", "v1", "salt", 60, 0, "UTC", null
        );
        SchedIdemException e = assertThrows(SchedIdemException.class, () -> service.evaluate(request));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testTriggerKeyTooLongThrowsException() {
        StringBuilder longKey = new StringBuilder();
        for (int i = 0; i <= SchedIdemConfig.MAX_TRIGGER_KEY_LENGTH; i++) {
            longKey.append("a");
        }
        SchedIdemRequest request = new SchedIdemRequest(
                longKey.toString(), "0 12 * * ?", "v1", "salt", 60, 0, "UTC", null
        );
        SchedIdemException e = assertThrows(SchedIdemException.class, () -> service.evaluate(request));
        assertEquals("TRIGGER_KEY_TOO_LONG", e.getErrorCode());
    }

    @Test
    void testIdemSaltTooLongThrowsException() {
        StringBuilder longSalt = new StringBuilder();
        for (int i = 0; i <= SchedIdemConfig.MAX_IDEM_SALT_LENGTH; i++) {
            longSalt.append("a");
        }
        SchedIdemRequest request = new SchedIdemRequest(
                "job-1", "0 12 * * ?", "v1", longSalt.toString(), 60, 0, "UTC", null
        );
        SchedIdemException e = assertThrows(SchedIdemException.class, () -> service.evaluate(request));
        assertEquals("SALT_TOO_LONG", e.getErrorCode());
    }

    @Test
    void testNullScheduleExpressionThrowsException() {
        SchedIdemRequest request = new SchedIdemRequest(
                "job-1", null, "v1", "salt", 60, 0, "UTC", null
        );
        SchedIdemException e = assertThrows(SchedIdemException.class, () -> service.evaluate(request));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testBlankScheduleExpressionThrowsException() {
        SchedIdemRequest request = new SchedIdemRequest(
                "job-1", "   ", "v1", "salt", 60, 0, "UTC", null
        );
        SchedIdemException e = assertThrows(SchedIdemException.class, () -> service.evaluate(request));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testScheduleExpressionTooLongThrowsException() {
        StringBuilder longExpr = new StringBuilder();
        for (int i = 0; i <= SchedIdemConfig.MAX_SCHEDULE_EXPRESSION_LENGTH; i++) {
            longExpr.append("* ");
        }
        SchedIdemRequest request = new SchedIdemRequest(
                "job-1", longExpr.toString(), "v1", "salt", 60, 0, "UTC", null
        );
        SchedIdemException e = assertThrows(SchedIdemException.class, () -> service.evaluate(request));
        assertEquals("SCHEDULE_TOO_LONG", e.getErrorCode());
    }

    @Test
    void testInvalidWindowSecondsThrowsException() {
        SchedIdemRequest request = new SchedIdemRequest(
                "job-1", "0 12 * * ?", "v1", "salt", 0, 0, "UTC", null
        );
        SchedIdemException e = assertThrows(SchedIdemException.class, () -> service.evaluate(request));
        assertEquals("INVALID_WINDOW", e.getErrorCode());
    }

    @Test
    void testWindowSecondsExceedsMaxThrowsException() {
        SchedIdemRequest request = new SchedIdemRequest(
                "job-1", "0 12 * * ?", "v1", "salt", SchedIdemConfig.MAX_WINDOW_SECONDS + 1, 0, "UTC", null
        );
        SchedIdemException e = assertThrows(SchedIdemException.class, () -> service.evaluate(request));
        assertEquals("INVALID_WINDOW", e.getErrorCode());
    }

    @Test
    void testNegativeMissToleranceThrowsException() {
        SchedIdemRequest request = new SchedIdemRequest(
                "job-1", "0 12 * * ?", "v1", "salt", 60, -1, "UTC", null
        );
        SchedIdemException e = assertThrows(SchedIdemException.class, () -> service.evaluate(request));
        assertEquals("INVALID_TOLERANCE", e.getErrorCode());
    }

    @Test
    void testWindowConflictThrowsException() {
        SchedIdemRequest request = new SchedIdemRequest(
                "job-1", "0 12 * * ?", "v1", "salt",
                SchedIdemConfig.MAX_WINDOW_SECONDS, SchedIdemConfig.MAX_MISS_TOLERANCE_SECONDS, "UTC", null
        );
        SchedIdemException e = assertThrows(SchedIdemException.class, () -> service.evaluate(request));
        assertEquals("WINDOW_CONFLICT", e.getErrorCode());
    }

    @Test
    void testInvalidTimezoneThrowsException() {
        SchedIdemRequest request = new SchedIdemRequest(
                "job-1", "0 12 * * ?", "v1", "salt", 60, 0, "Invalid/Timezone", null
        );
        SchedIdemException e = assertThrows(SchedIdemException.class, () -> service.evaluate(request));
        assertEquals("INVALID_TIMEZONE", e.getErrorCode());
    }

    @Test
    void testInvalidCronFieldCountThrowsException() {
        SchedIdemRequest request = new SchedIdemRequest(
                "job-1", "0 12 * * ? * extra", "v1", "salt", 60, 0, "UTC", null
        );
        SchedIdemException e = assertThrows(SchedIdemException.class, () -> service.evaluate(request));
        assertEquals("INVALID_FIELD_COUNT", e.getErrorCode());
    }

    @Test
    void testInvalidCronMinuteValueThrowsException() {
        SchedIdemRequest request = new SchedIdemRequest(
                "job-1", "60 12 * * ?", "v1", "salt", 60, 0, "UTC", null
        );
        SchedIdemException e = assertThrows(SchedIdemException.class, () -> service.evaluate(request));
        assertEquals("INVALID_VALUE", e.getErrorCode());
    }

    @Test
    void testInvalidCronHourValueThrowsException() {
        SchedIdemRequest request = new SchedIdemRequest(
                "job-1", "0 24 * * ?", "v1", "salt", 60, 0, "UTC", null
        );
        SchedIdemException e = assertThrows(SchedIdemException.class, () -> service.evaluate(request));
        assertEquals("INVALID_VALUE", e.getErrorCode());
    }

    @Test
    void testInvalidCronDayOfMonthValueThrowsException() {
        SchedIdemRequest request = new SchedIdemRequest(
                "job-1", "0 12 32 * ?", "v1", "salt", 60, 0, "UTC", null
        );
        SchedIdemException e = assertThrows(SchedIdemException.class, () -> service.evaluate(request));
        assertEquals("INVALID_VALUE", e.getErrorCode());
    }

    @Test
    void testInvalidCronMonthValueThrowsException() {
        SchedIdemRequest request = new SchedIdemRequest(
                "job-1", "0 12 * 13 ?", "v1", "salt", 60, 0, "UTC", null
        );
        SchedIdemException e = assertThrows(SchedIdemException.class, () -> service.evaluate(request));
        assertEquals("INVALID_VALUE", e.getErrorCode());
    }

    @Test
    void testInvalidCronDayOfWeekValueThrowsException() {
        SchedIdemRequest request = new SchedIdemRequest(
                "job-1", "0 12 * * 8", "v1", "salt", 60, 0, "UTC", null
        );
        SchedIdemException e = assertThrows(SchedIdemException.class, () -> service.evaluate(request));
        assertEquals("INVALID_VALUE", e.getErrorCode());
    }

    @Test
    void testInvalidCronSecondValueThrowsException() {
        SchedIdemRequest request = new SchedIdemRequest(
                "job-1", "60 0 12 * * ?", "v1", "salt", 60, 0, "UTC", null
        );
        SchedIdemException e = assertThrows(SchedIdemException.class, () -> service.evaluate(request));
        assertEquals("INVALID_VALUE", e.getErrorCode());
    }

    @Test
    void testCronRangeStartGreaterThanEndThrowsException() {
        SchedIdemRequest request = new SchedIdemRequest(
                "job-1", "10-5 * * * ?", "v1", "salt", 60, 0, "UTC", null
        );
        SchedIdemException e = assertThrows(SchedIdemException.class, () -> service.evaluate(request));
        assertEquals("INVALID_VALUE", e.getErrorCode());
    }

    @Test
    void testCronNegativeStepThrowsException() {
        SchedIdemRequest request = new SchedIdemRequest(
                "job-1", "0/-1 * * * ?", "v1", "salt", 60, 0, "UTC", null
        );
        SchedIdemException e = assertThrows(SchedIdemException.class, () -> service.evaluate(request));
        assertEquals("INVALID_VALUE", e.getErrorCode());
    }

    @Test
    void testCronZeroStepThrowsException() {
        SchedIdemRequest request = new SchedIdemRequest(
                "job-1", "0/0 * * * ?", "v1", "salt", 60, 0, "UTC", null
        );
        SchedIdemException e = assertThrows(SchedIdemException.class, () -> service.evaluate(request));
        assertEquals("INVALID_VALUE", e.getErrorCode());
    }

    @Test
    void testDefaultWindowAndToleranceValues() {
        SchedIdemRequest request = new SchedIdemRequest(
                "job-default", "0 12 * * ?", "v1", "salt",
                null, null, "UTC", null
        );
        assertEquals(SchedIdemConfig.DEFAULT_WINDOW_SECONDS, request.getWindowSecondsOrDefault());
        assertEquals(SchedIdemConfig.DEFAULT_MISS_TOLERANCE_SECONDS, request.getMissToleranceSecondsOrDefault());
    }
}
