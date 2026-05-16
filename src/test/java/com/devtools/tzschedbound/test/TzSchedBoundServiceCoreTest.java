package com.devtools.tzschedbound.test;

import com.devtools.tzschedbound.*;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class TzSchedBoundServiceCoreTest {

    private final TzSchedBoundService service = new TzSchedBoundService();

    @Test
    public void testNaturalDayBoundary() {
        TzSchedBoundRequest request = new TzSchedBoundRequest(
                "America/New_York",
                BoundaryType.NATURAL_DAY,
                IntervalMode.HALF_OPEN,
                Instant.parse("2024-03-10T12:00:00Z"),
                null,
                null,
                1
        );

        TzSchedBoundResult result = service.calculateBoundary(request);

        assertNotNull(result);
        assertEquals("America/New_York", result.timeZone());
        assertEquals(BoundaryType.NATURAL_DAY, result.boundaryType());
        assertEquals(IntervalMode.HALF_OPEN, result.intervalMode());
        assertNotNull(result.startInstant());
        assertNotNull(result.endInstant());
    }

    @Test
    public void testNaturalWeekBoundary() {
        TzSchedBoundRequest request = new TzSchedBoundRequest(
                "Europe/London",
                BoundaryType.NATURAL_WEEK,
                IntervalMode.HALF_OPEN,
                Instant.parse("2024-03-15T12:00:00Z"),
                null,
                null,
                1
        );

        TzSchedBoundResult result = service.calculateBoundary(request);

        assertNotNull(result);
        ZonedDateTime start = result.startInstant().atZone(java.time.ZoneId.of("Europe/London"));
        assertEquals(DayOfWeek.MONDAY, start.getDayOfWeek());
    }

    @Test
    public void testNaturalMonthBoundary() {
        TzSchedBoundRequest request = new TzSchedBoundRequest(
                "Asia/Tokyo",
                BoundaryType.NATURAL_MONTH,
                IntervalMode.HALF_OPEN,
                Instant.parse("2024-03-15T12:00:00Z"),
                null,
                null,
                1
        );

        TzSchedBoundResult result = service.calculateBoundary(request);

        assertNotNull(result);
        ZonedDateTime start = result.startInstant().atZone(java.time.ZoneId.of("Asia/Tokyo"));
        assertEquals(1, start.getDayOfMonth());
    }

    @Test
    public void testFiscalWeekBoundary() {
        TzSchedBoundRequest request = new TzSchedBoundRequest(
                "America/Chicago",
                BoundaryType.FISCAL_WEEK,
                IntervalMode.HALF_OPEN,
                Instant.parse("2024-03-15T12:00:00Z"),
                FiscalWeekStart.SUNDAY,
                FiscalWeekYearRule.MAJORITY_YEAR,
                1
        );

        TzSchedBoundResult result = service.calculateBoundary(request);

        assertNotNull(result);
        ZonedDateTime start = result.startInstant().atZone(java.time.ZoneId.of("America/Chicago"));
        assertEquals(DayOfWeek.SUNDAY, start.getDayOfWeek());
    }

    @Test
    public void testClosedInterval() {
        TzSchedBoundRequest request = new TzSchedBoundRequest(
                "UTC",
                BoundaryType.NATURAL_DAY,
                IntervalMode.CLOSED,
                Instant.parse("2024-03-10T12:00:00Z"),
                null,
                null,
                1
        );

        TzSchedBoundResult result = service.calculateBoundary(request);

        assertNotNull(result);
        ZonedDateTime end = result.endInstant().atZone(java.time.ZoneId.of("UTC"));
        assertEquals(23, end.getHour());
        assertEquals(59, end.getMinute());
    }

    @Test
    public void testDstTransitionNearStart() {
        TzSchedBoundRequest request = new TzSchedBoundRequest(
                "America/New_York",
                BoundaryType.NATURAL_DAY,
                IntervalMode.HALF_OPEN,
                Instant.parse("2024-03-10T06:00:00Z"),
                null,
                null,
                1
        );

        TzSchedBoundResult result = service.calculateBoundary(request);

        assertNotNull(result);
        assertTrue(result.dstTransitionNearStart() || result.dstTransitionNearEnd());
    }

    @Test
    public void testInvalidTimezone() {
        TzSchedBoundRequest request = new TzSchedBoundRequest(
                "Invalid/Timezone",
                BoundaryType.NATURAL_DAY,
                IntervalMode.HALF_OPEN,
                Instant.now(),
                null,
                null,
                1
        );

        assertThrows(TzSchedBoundException.class, () -> service.calculateBoundary(request));
    }

    @Test
    public void testSpanExceeded() {
        TzSchedBoundRequest request = new TzSchedBoundRequest(
                "UTC",
                BoundaryType.NATURAL_DAY,
                IntervalMode.HALF_OPEN,
                Instant.now(),
                null,
                null,
                400
        );

        TzSchedBoundException exception = assertThrows(TzSchedBoundException.class,
                () -> service.calculateBoundary(request));
        assertEquals("SPAN_EXCEEDED", exception.getErrorCode());
    }

    @Test
    public void testNegativeSpan() {
        TzSchedBoundRequest request = new TzSchedBoundRequest(
                "UTC",
                BoundaryType.NATURAL_DAY,
                IntervalMode.HALF_OPEN,
                Instant.now(),
                null,
                null,
                -1
        );

        TzSchedBoundException exception = assertThrows(TzSchedBoundException.class,
                () -> service.calculateBoundary(request));
        assertEquals("INVALID_SPAN", exception.getErrorCode());
    }

    @Test
    public void testFiscalWeekMissingStartDay() {
        TzSchedBoundRequest request = new TzSchedBoundRequest(
                "UTC",
                BoundaryType.FISCAL_WEEK,
                IntervalMode.HALF_OPEN,
                Instant.now(),
                null,
                null,
                1
        );

        TzSchedBoundException exception = assertThrows(TzSchedBoundException.class,
                () -> service.calculateBoundary(request));
        assertEquals("INVALID_FISCAL_WEEK_PARAMS", exception.getErrorCode());
    }

    @Test
    public void testBatchCalculation() {
        TzSchedBoundRequest item1 = new TzSchedBoundRequest(
                "UTC",
                BoundaryType.NATURAL_DAY,
                IntervalMode.HALF_OPEN,
                Instant.parse("2024-03-10T12:00:00Z"),
                null,
                null,
                1
        );
        TzSchedBoundRequest item2 = new TzSchedBoundRequest(
                "America/New_York",
                BoundaryType.NATURAL_WEEK,
                IntervalMode.HALF_OPEN,
                Instant.parse("2024-03-15T12:00:00Z"),
                null,
                null,
                1
        );

        TzSchedBoundBatchRequest batchRequest = new TzSchedBoundBatchRequest(
                List.of(item1, item2),
                false
        );

        TzSchedBoundBatchResult result = service.calculateBatch(batchRequest);

        assertNotNull(result);
        assertTrue(result.allSuccess());
        assertEquals(2, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(0, result.failureCount());
        assertFalse(result.truncated());
    }

    @Test
    public void testBatchWithFailFast() {
        TzSchedBoundRequest item1 = new TzSchedBoundRequest(
                "Invalid/Timezone",
                BoundaryType.NATURAL_DAY,
                IntervalMode.HALF_OPEN,
                Instant.now(),
                null,
                null,
                1
        );
        TzSchedBoundRequest item2 = new TzSchedBoundRequest(
                "UTC",
                BoundaryType.NATURAL_DAY,
                IntervalMode.HALF_OPEN,
                Instant.now(),
                null,
                null,
                1
        );

        TzSchedBoundBatchRequest batchRequest = new TzSchedBoundBatchRequest(
                List.of(item1, item2),
                true
        );

        TzSchedBoundBatchResult result = service.calculateBatch(batchRequest);

        assertNotNull(result);
        assertFalse(result.allSuccess());
        assertTrue(result.truncated());
        assertEquals(1, result.failureCount());
    }

    @Test
    public void testBatchSizeExceeded() {
        List<TzSchedBoundRequest> items = new java.util.ArrayList<>();
        for (int i = 0; i < 150; i++) {
            items.add(new TzSchedBoundRequest(
                    "UTC",
                    BoundaryType.NATURAL_DAY,
                    IntervalMode.HALF_OPEN,
                    Instant.now(),
                    null,
                    null,
                    1
            ));
        }

        TzSchedBoundBatchRequest batchRequest = new TzSchedBoundBatchRequest(items, false);

        TzSchedBoundException exception = assertThrows(TzSchedBoundException.class,
                () -> service.calculateBatch(batchRequest));
        assertEquals("BATCH_SIZE_EXCEEDED", exception.getErrorCode());
    }

    @Test
    public void testDefaultValues() {
        TzSchedBoundRequest request = new TzSchedBoundRequest(
                "UTC",
                BoundaryType.NATURAL_DAY,
                null,
                null,
                null,
                null,
                null
        );

        TzSchedBoundResult result = service.calculateBoundary(request);

        assertNotNull(result);
        assertEquals(IntervalMode.HALF_OPEN, result.intervalMode());
        assertNotNull(result.referenceUtc());
    }

    @Test
    public void testSpanOfSevenDays() {
        TzSchedBoundRequest request = new TzSchedBoundRequest(
                "UTC",
                BoundaryType.NATURAL_DAY,
                IntervalMode.HALF_OPEN,
                Instant.parse("2024-01-01T12:00:00Z"),
                null,
                null,
                7
        );

        TzSchedBoundResult result = service.calculateBoundary(request);

        assertNotNull(result);
        long daysBetween = ChronoUnit.DAYS.between(result.startInstant(), result.endInstant());
        assertEquals(7, daysBetween);
    }
}
