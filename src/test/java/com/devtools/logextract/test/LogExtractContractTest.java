package com.devtools.logextract.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.logextract.LogExtractBatchRequest;
import com.devtools.logextract.LogExtractBatchResult;
import com.devtools.logextract.LogExtractException;
import com.devtools.logextract.LogExtractRequest;
import com.devtools.logextract.LogExtractResult;
import com.devtools.logextract.LogExtractService;
import com.devtools.logextract.LogFormat;
import com.devtools.logextract.LogLevel;

class LogExtractContractTest {

    private LogExtractService service;

    @BeforeEach
    void setUp() {
        service = new LogExtractService();
    }

    @Test
    void testHttpContractSingleExtractSuccess() {
        String logLine = "2024-01-15 10:30:45 INFO [main] com.example.Application - Server started";
        LogExtractResult result = service.extract(new LogExtractRequest(logLine, LogFormat.AUTO, "UTC"));

        assertTrue(result.matched());
        assertNotNull(result.detectedFormat());
        assertNotNull(result.level());
        assertNotNull(result.timestampRaw());
        assertNotNull(result.message());
        assertNotNull(result.logger());
        assertNotNull(result.thread());
        assertNull(result.errorCode());
        assertNull(result.errorMessage());
    }

    @Test
    void testHttpContractSingleExtractNoMatch() {
        String logLine = "This is not a recognized log format";
        LogExtractResult result = service.extract(new LogExtractRequest(logLine, LogFormat.AUTO, "UTC"));

        assertFalse(result.matched());
        assertNull(result.detectedFormat());
        assertEquals(LogLevel.UNKNOWN, result.level());
        assertNull(result.timestamp());
        assertEquals("NO_MATCH", result.errorCode());
        assertNotNull(result.errorMessage());
    }

    @Test
    void testHttpContractSingleExtractErrorInvalidTimezone() {
        String logLine = "2024-01-15 10:30:45 INFO [main] Test - message";
        LogExtractException e = assertThrows(LogExtractException.class,
                () -> service.extract(new LogExtractRequest(logLine, LogFormat.AUTO, "Invalid/Timezone")));
        assertEquals("INVALID_TIMEZONE", e.getErrorCode());
        assertNotNull(e.getMessage());
    }

    @Test
    void testHttpContractSingleExtractErrorNullInput() {
        LogExtractException e = assertThrows(LogExtractException.class,
                () -> service.extract(new LogExtractRequest(null, LogFormat.AUTO, "UTC")));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testHttpContractSingleExtractErrorLineTooLong() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 9000; i++) {
            sb.append('a');
        }
        LogExtractException e = assertThrows(LogExtractException.class,
                () -> service.extract(new LogExtractRequest(sb.toString(), LogFormat.AUTO, "UTC")));
        assertEquals("LINE_TOO_LONG", e.getErrorCode());
    }

    @Test
    void testHttpContractBatchExtractSuccess() {
        List<String> logLines = Arrays.asList(
                "2024-01-15 10:30:45 INFO [main] com.example.App - Started",
                "2024-01-15 10:30:46 DEBUG [pool-1] com.example.Service - Processing"
        );
        LogExtractBatchResult result = service.batchExtract(
                new LogExtractBatchRequest(logLines, LogFormat.AUTO, "UTC", false));

        assertTrue(result.allSuccess());
        assertEquals(2, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(0, result.noMatchCount());
        assertEquals(0, result.failureCount());
        assertEquals(2, result.items().size());

        for (LogExtractBatchResult.BatchResultItem item : result.items()) {
            assertTrue(item.matched());
            assertNull(item.errorCode());
            assertNull(item.errorMessage());
            assertNotNull(item.result());
            assertTrue(item.result().matched());
        }
    }

    @Test
    void testHttpContractBatchExtractPartialSuccess() {
        List<String> logLines = Arrays.asList(
                "2024-01-15 10:30:45 INFO [main] com.example.App - Started",
                "random text that does not match any format",
                "2024-01-15 10:30:47 ERROR [task-1] com.example.Handler - Failed"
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

        assertFalse(result.items().get(1).matched());
        assertNotNull(result.items().get(1).result());
        assertEquals("NO_MATCH", result.items().get(1).result().errorCode());

        assertTrue(result.items().get(2).matched());
    }

    @Test
    void testHttpContractBatchExtractErrorNull() {
        LogExtractException e = assertThrows(LogExtractException.class,
                () -> service.batchExtract(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testHttpContractBatchExtractErrorNullLines() {
        LogExtractException e = assertThrows(LogExtractException.class,
                () -> service.batchExtract(
                        new LogExtractBatchRequest(null, LogFormat.AUTO, "UTC", false)));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testHttpContractBatchExtractErrorBatchTooLarge() {
        List<String> logLines = Arrays.asList(new String[101]);
        LogExtractException e = assertThrows(LogExtractException.class,
                () -> service.batchExtract(
                        new LogExtractBatchRequest(logLines, LogFormat.AUTO, "UTC", false)));
        assertEquals("BATCH_TOO_LARGE", e.getErrorCode());
    }

    @Test
    void testResponseFieldContractSingleSuccess() {
        String logLine = "2024-01-15 10:30:45.123 INFO [main] com.example.App - Test message";
        LogExtractResult result = service.extract(new LogExtractRequest(logLine, LogFormat.AUTO, "UTC"));

        assertTrue(result.matched());
        assertEquals(LogFormat.LOG4J, result.detectedFormat());
        assertEquals(LogLevel.INFO, result.level());
        assertNotNull(result.timestamp());
        assertEquals("2024-01-15 10:30:45.123", result.timestampRaw());
        assertEquals("Test message", result.message());
        assertEquals("com.example.App", result.logger());
        assertEquals("main", result.thread());
        assertEquals(logLine.length(), result.lineLength());
        assertNull(result.errorCode());
        assertNull(result.errorMessage());
    }

    @Test
    void testResponseFieldContractSingleNoMatch() {
        String logLine = "plain text without structure";
        LogExtractResult result = service.extract(new LogExtractRequest(logLine, LogFormat.AUTO, "UTC"));

        assertFalse(result.matched());
        assertNull(result.detectedFormat());
        assertEquals(LogLevel.UNKNOWN, result.level());
        assertNull(result.timestamp());
        assertNull(result.timestampRaw());
        assertNull(result.message());
        assertNull(result.logger());
        assertNull(result.thread());
        assertEquals(logLine.length(), result.lineLength());
        assertEquals("NO_MATCH", result.errorCode());
        assertNotNull(result.errorMessage());
    }

    @Test
    void testErrorResponseFieldsContract() {
        try {
            service.extract(new LogExtractRequest(null, LogFormat.AUTO, "UTC"));
            fail("Should have thrown exception");
        } catch (LogExtractException e) {
            assertNotNull(e.getErrorCode());
            assertNotNull(e.getMessage());
            assertEquals("NULL_INPUT", e.getErrorCode());
            assertTrue(!e.getMessage().isEmpty());
        }
    }

    @Test
    void testFormatDetectionDeterminism() {
        String logLine = "2024-01-15 10:30:45 INFO [main] Test - message";
        LogExtractResult result1 = service.extract(new LogExtractRequest(logLine, LogFormat.AUTO, "UTC"));
        LogExtractResult result2 = service.extract(new LogExtractRequest(logLine, LogFormat.AUTO, "UTC"));
        LogExtractResult result3 = service.extract(new LogExtractRequest(logLine, LogFormat.AUTO, "UTC"));

        assertEquals(result1.detectedFormat(), result2.detectedFormat());
        assertEquals(result2.detectedFormat(), result3.detectedFormat());
        assertEquals(result1.level(), result2.level());
        assertEquals(result2.level(), result3.level());
        assertEquals(result1.timestampRaw(), result2.timestampRaw());
        assertEquals(result2.timestampRaw(), result3.timestampRaw());
    }

    @Test
    void testLogLevelDeterminism() {
        String logLine = "{\"level\":\"ERROR\",\"timestamp\":\"2024-01-15T10:30:45Z\",\"message\":\"test\"}";
        LogExtractResult result1 = service.extract(new LogExtractRequest(logLine, LogFormat.JSON, "UTC"));
        LogExtractResult result2 = service.extract(new LogExtractRequest(logLine, LogFormat.JSON, "UTC"));

        assertEquals(result1.level(), result2.level());
        assertEquals(LogLevel.ERROR, result1.level());
    }

    @Test
    void testBatchOrderPreservationContract() {
        List<String> logLines = Arrays.asList(
                "2024-01-15 10:30:45 INFO [main] First - message",
                "2024-01-15 10:30:46 WARN [pool] Second - message",
                "2024-01-15 10:30:47 ERROR [task] Third - message"
        );
        LogExtractBatchResult result = service.batchExtract(
                new LogExtractBatchRequest(logLines, LogFormat.AUTO, "UTC", false));

        assertEquals(3, result.items().size());
        assertEquals(0, result.items().get(0).index());
        assertEquals(1, result.items().get(1).index());
        assertEquals(2, result.items().get(2).index());

        assertEquals(LogLevel.INFO, result.items().get(0).result().level());
        assertEquals(LogLevel.WARN, result.items().get(1).result().level());
        assertEquals(LogLevel.ERROR, result.items().get(2).result().level());
    }

    @Test
    void testCurlExampleValidation() {
        String curlExampleLogLine = "2024-01-15 10:30:45.123 INFO [main] com.example.Application - Server started on port 8080";
        LogExtractResult result = service.extract(new LogExtractRequest(curlExampleLogLine, LogFormat.AUTO, "UTC"));

        assertTrue(result.matched());
        assertEquals(LogFormat.LOG4J, result.detectedFormat());
        assertEquals(LogLevel.INFO, result.level());
        assertEquals("Server started on port 8080", result.message());
        assertEquals("com.example.Application", result.logger());
    }

    @Test
    void testBatchCurlExampleValidation() {
        List<String> logLines = Arrays.asList(
                "2024-01-15 10:30:45 INFO [main] com.example.App - Started",
                "{\"level\":\"warn\",\"ts\":1705314646.123456,\"msg\":\"Memory usage high\"}",
                "random text that does not match",
                "10.0.0.1 - - [15/Jan/2024:10:30:47 +0000] \"POST /api\" 500 567"
        );
        LogExtractBatchResult result = service.batchExtract(
                new LogExtractBatchRequest(logLines, LogFormat.AUTO, "UTC", false));

        assertFalse(result.allSuccess());
        assertEquals(4, result.totalCount());
        assertEquals(3, result.successCount());
        assertEquals(1, result.noMatchCount());

        assertTrue(result.items().get(0).matched());
        assertEquals(LogFormat.LOG4J, result.items().get(0).result().detectedFormat());

        assertTrue(result.items().get(1).matched());
        assertEquals(LogFormat.GOLANG_ZAP, result.items().get(1).result().detectedFormat());

        assertFalse(result.items().get(2).matched());

        assertTrue(result.items().get(3).matched());
        assertEquals(LogFormat.NGINX, result.items().get(3).result().detectedFormat());
        assertEquals(LogLevel.ERROR, result.items().get(3).result().level());
    }
}
