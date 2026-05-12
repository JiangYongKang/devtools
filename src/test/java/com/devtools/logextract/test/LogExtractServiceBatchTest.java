package com.devtools.logextract.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.logextract.LogExtractBatchRequest;
import com.devtools.logextract.LogExtractBatchResult;
import com.devtools.logextract.LogExtractException;
import com.devtools.logextract.LogExtractService;
import com.devtools.logextract.LogFormat;

class LogExtractServiceBatchTest {

    private LogExtractService service;

    @BeforeEach
    void setUp() {
        service = new LogExtractService();
    }

    @Test
    void testBatchAllSuccess() {
        List<String> logLines = Arrays.asList(
                "2024-01-15 10:30:45 INFO [main] com.example.App - Started",
                "2024-01-15 10:30:46 DEBUG [pool-1] com.example.Service - Processing",
                "2024-01-15 10:30:47 ERROR [task-1] com.example.Handler - Failed"
        );
        LogExtractBatchResult result = service.batchExtract(
                new LogExtractBatchRequest(logLines, LogFormat.AUTO, "UTC", false));

        assertTrue(result.allSuccess());
        assertEquals(3, result.totalCount());
        assertEquals(3, result.successCount());
        assertEquals(0, result.noMatchCount());
        assertEquals(0, result.failureCount());
        assertEquals(3, result.items().size());

        for (LogExtractBatchResult.BatchResultItem item : result.items()) {
            assertTrue(item.matched());
            assertNotNull(item.result());
            assertTrue(item.result().matched());
        }
    }

    @Test
    void testBatchMixedSuccessAndNoMatch() {
        List<String> logLines = Arrays.asList(
                "2024-01-15 10:30:45 INFO [main] com.example.App - Started",
                "this is random text that does not match",
                "2024-01-15 10:30:47 WARN [pool-1] com.example.Service - Warning"
        );
        LogExtractBatchResult result = service.batchExtract(
                new LogExtractBatchRequest(logLines, LogFormat.AUTO, "UTC", false));

        assertFalse(result.allSuccess());
        assertEquals(3, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(1, result.noMatchCount());
        assertEquals(0, result.failureCount());

        assertTrue(result.items().get(0).matched());
        assertNotNull(result.items().get(0).result());
        assertTrue(result.items().get(0).result().matched());

        assertFalse(result.items().get(1).matched());
        assertNotNull(result.items().get(1).result());
        assertFalse(result.items().get(1).result().matched());
        assertEquals("NO_MATCH", result.items().get(1).result().errorCode());

        assertTrue(result.items().get(2).matched());
    }

    @Test
    void testBatchWithEmptyLine() {
        List<String> logLines = Arrays.asList(
                "2024-01-15 10:30:45 INFO [main] Test - message",
                "",
                "2024-01-15 10:30:47 DEBUG [main] Test - message"
        );
        LogExtractBatchResult result = service.batchExtract(
                new LogExtractBatchRequest(logLines, LogFormat.AUTO, "UTC", false));

        assertFalse(result.allSuccess());
        assertEquals(3, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(1, result.noMatchCount());

        assertFalse(result.items().get(1).matched());
        assertEquals("NO_MATCH", result.items().get(1).result().errorCode());
    }

    @Test
    void testBatchFailFastStrategy() {
        List<String> logLines = Arrays.asList(
                "2024-01-15 10:30:45 INFO [main] Test - message",
                null,
                "2024-01-15 10:30:47 DEBUG [main] Test - message"
        );
        LogExtractBatchResult result = service.batchExtract(
                new LogExtractBatchRequest(logLines, LogFormat.AUTO, "UTC", true));

        assertEquals(3, result.totalCount());
        assertEquals(1, result.successCount());
        assertEquals(2, result.failureCount());

        assertTrue(result.items().get(0).matched());

        assertFalse(result.items().get(1).matched());
        assertEquals("NULL_INPUT", result.items().get(1).errorCode());

        assertFalse(result.items().get(2).matched());
        assertEquals("NOT_PROCESSED", result.items().get(2).errorCode());
    }

    @Test
    void testBatchWithoutFailFast() {
        List<String> logLines = Arrays.asList(
                "2024-01-15 10:30:45 INFO [main] Test - message",
                null,
                "2024-01-15 10:30:47 DEBUG [main] Test - message"
        );
        LogExtractBatchResult result = service.batchExtract(
                new LogExtractBatchRequest(logLines, LogFormat.AUTO, "UTC", false));

        assertEquals(3, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(1, result.failureCount());

        assertTrue(result.items().get(0).matched());
        assertFalse(result.items().get(1).matched());
        assertTrue(result.items().get(2).matched());
    }

    @Test
    void testBatchSizeLimitExceeded() {
        List<String> logLines = Arrays.asList(new String[101]);
        LogExtractException e = assertThrows(LogExtractException.class,
                () -> service.batchExtract(
                        new LogExtractBatchRequest(logLines, LogFormat.AUTO, "UTC", false)));
        assertEquals("BATCH_TOO_LARGE", e.getErrorCode());
    }

    @Test
    void testBatchProductLimitExceeded() {
        StringBuilder longLine = new StringBuilder();
        for (int i = 0; i < 1100; i++) {
            longLine.append('a');
        }
        List<String> logLines = Arrays.asList(
                longLine.toString(),
                longLine.toString(),
                longLine.toString(),
                longLine.toString(),
                longLine.toString(),
                longLine.toString(),
                longLine.toString(),
                longLine.toString(),
                longLine.toString(),
                longLine.toString()
        );
        LogExtractException e = assertThrows(LogExtractException.class,
                () -> service.batchExtract(
                        new LogExtractBatchRequest(logLines, LogFormat.AUTO, "UTC", false)));
        assertEquals("BATCH_PRODUCT_EXCEEDED", e.getErrorCode());
    }

    @Test
    void testBatchNullRequestThrowsException() {
        LogExtractException e = assertThrows(LogExtractException.class,
                () -> service.batchExtract(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testBatchNullLogLinesThrowsException() {
        LogExtractException e = assertThrows(LogExtractException.class,
                () -> service.batchExtract(
                        new LogExtractBatchRequest(null, LogFormat.AUTO, "UTC", false)));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testBatchOrderPreservation() {
        List<String> logLines = Arrays.asList(
                "2024-01-15 10:30:45 INFO [main] First - message1",
                "2024-01-15 10:30:46 DEBUG [pool] Second - message2",
                "2024-01-15 10:30:47 WARN [task] Third - message3"
        );
        LogExtractBatchResult result = service.batchExtract(
                new LogExtractBatchRequest(logLines, LogFormat.AUTO, "UTC", false));

        assertEquals(3, result.items().size());
        assertEquals(0, result.items().get(0).index());
        assertEquals(1, result.items().get(1).index());
        assertEquals(2, result.items().get(2).index());

        assertEquals("First", result.items().get(0).result().logger().substring(0, 5));
        assertEquals("Second", result.items().get(1).result().logger().substring(0, 6));
        assertEquals("Third", result.items().get(2).result().logger().substring(0, 5));
    }

    @Test
    void testBatchWithInvalidTimezone() {
        List<String> logLines = Arrays.asList(
                "2024-01-15 10:30:45 INFO [main] Test - message"
        );
        LogExtractException e = assertThrows(LogExtractException.class,
                () -> service.batchExtract(
                        new LogExtractBatchRequest(logLines, LogFormat.AUTO, "Invalid/Zone", false)));
        assertEquals("INVALID_TIMEZONE", e.getErrorCode());
    }

    @Test
    void testBatchWithTooLongLine() {
        StringBuilder longLine = new StringBuilder();
        for (int i = 0; i < 9000; i++) {
            longLine.append('a');
        }
        List<String> logLines = Arrays.asList(
                "2024-01-15 10:30:45 INFO [main] Test - message",
                longLine.toString(),
                "2024-01-15 10:30:47 DEBUG [main] Test - message"
        );
        LogExtractBatchResult result = service.batchExtract(
                new LogExtractBatchRequest(logLines, LogFormat.AUTO, "UTC", false));

        assertEquals(3, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(1, result.failureCount());

        assertTrue(result.items().get(0).matched());
        assertFalse(result.items().get(1).matched());
        assertEquals("LINE_TOO_LONG", result.items().get(1).errorCode());
        assertTrue(result.items().get(2).matched());
    }
}
