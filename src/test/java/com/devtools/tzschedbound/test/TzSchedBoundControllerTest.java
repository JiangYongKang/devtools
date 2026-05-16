package com.devtools.tzschedbound.test;

import com.devtools.tzschedbound.*;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class TzSchedBoundControllerTest {

    private final TzSchedBoundService service = new TzSchedBoundService();
    private final TzSchedBoundController controller = new TzSchedBoundController(service);

    @Test
    public void testCalculateSuccess() {
        TzSchedBoundApiRequest request = new TzSchedBoundApiRequest(
                "UTC",
                BoundaryType.NATURAL_DAY,
                IntervalMode.HALF_OPEN,
                Instant.parse("2024-03-10T12:00:00Z"),
                null,
                null,
                1
        );

        ResponseEntity<TzSchedBoundApiResponse<TzSchedBoundResult>> response = controller.calculate(request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().success());
        assertNotNull(response.getBody().data());
    }

    @Test
    public void testCalculateNullRequest() {
        ResponseEntity<TzSchedBoundApiResponse<TzSchedBoundResult>> response = controller.calculate(null);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().success());
        assertEquals("NULL_INPUT", response.getBody().errorCode());
    }

    @Test
    public void testCalculateInvalidTimezone() {
        TzSchedBoundApiRequest request = new TzSchedBoundApiRequest(
                "Invalid/Timezone",
                BoundaryType.NATURAL_DAY,
                IntervalMode.HALF_OPEN,
                Instant.now(),
                null,
                null,
                1
        );

        ResponseEntity<TzSchedBoundApiResponse<TzSchedBoundResult>> response = controller.calculate(request);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().success());
        assertEquals("INVALID_TIMEZONE", response.getBody().errorCode());
    }

    @Test
    public void testBatchSuccess() {
        TzSchedBoundApiRequest item1 = new TzSchedBoundApiRequest(
                "UTC",
                BoundaryType.NATURAL_DAY,
                IntervalMode.HALF_OPEN,
                Instant.parse("2024-03-10T12:00:00Z"),
                null,
                null,
                1
        );
        TzSchedBoundApiRequest item2 = new TzSchedBoundApiRequest(
                "America/New_York",
                BoundaryType.NATURAL_WEEK,
                IntervalMode.HALF_OPEN,
                Instant.parse("2024-03-15T12:00:00Z"),
                null,
                null,
                1
        );

        TzSchedBoundBatchApiRequest batchRequest = new TzSchedBoundBatchApiRequest(
                List.of(item1, item2),
                false
        );

        ResponseEntity<TzSchedBoundApiResponse<TzSchedBoundBatchResult>> response = controller.batch(batchRequest);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().success());
        assertNotNull(response.getBody().data());
        assertTrue(response.getBody().data().allSuccess());
    }

    @Test
    public void testBatchEmptyItems() {
        TzSchedBoundBatchApiRequest batchRequest = new TzSchedBoundBatchApiRequest(
                List.of(),
                false
        );

        ResponseEntity<TzSchedBoundApiResponse<TzSchedBoundBatchResult>> response = controller.batch(batchRequest);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().success());
        assertEquals("NULL_INPUT", response.getBody().errorCode());
    }

    @Test
    public void testBatchNullRequest() {
        ResponseEntity<TzSchedBoundApiResponse<TzSchedBoundBatchResult>> response = controller.batch(null);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().success());
        assertEquals("NULL_INPUT", response.getBody().errorCode());
    }

    @Test
    public void testBatchWithPartialFailure() {
        TzSchedBoundApiRequest item1 = new TzSchedBoundApiRequest(
                "Invalid/Timezone",
                BoundaryType.NATURAL_DAY,
                IntervalMode.HALF_OPEN,
                Instant.now(),
                null,
                null,
                1
        );
        TzSchedBoundApiRequest item2 = new TzSchedBoundApiRequest(
                "UTC",
                BoundaryType.NATURAL_DAY,
                IntervalMode.HALF_OPEN,
                Instant.now(),
                null,
                null,
                1
        );

        TzSchedBoundBatchApiRequest batchRequest = new TzSchedBoundBatchApiRequest(
                List.of(item1, item2),
                false
        );

        ResponseEntity<TzSchedBoundApiResponse<TzSchedBoundBatchResult>> response = controller.batch(batchRequest);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().success());
        assertNotNull(response.getBody().data());
        assertFalse(response.getBody().data().allSuccess());
        assertEquals(1, response.getBody().data().failureCount());
        assertEquals(1, response.getBody().data().successCount());
    }

    @Test
    public void testCalculateWithFiscalWeek() {
        TzSchedBoundApiRequest request = new TzSchedBoundApiRequest(
                "Europe/London",
                BoundaryType.FISCAL_WEEK,
                IntervalMode.CLOSED,
                Instant.parse("2024-03-15T12:00:00Z"),
                FiscalWeekStart.SATURDAY,
                FiscalWeekYearRule.ISO_8601,
                2
        );

        ResponseEntity<TzSchedBoundApiResponse<TzSchedBoundResult>> response = controller.calculate(request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().success());
        assertNotNull(response.getBody().data());
        assertEquals(BoundaryType.FISCAL_WEEK, response.getBody().data().boundaryType());
        assertEquals(IntervalMode.CLOSED, response.getBody().data().intervalMode());
    }
}
