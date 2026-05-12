package com.devtools.logextract.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.logextract.LogExtractException;
import com.devtools.logextract.LogExtractRequest;
import com.devtools.logextract.LogExtractResult;
import com.devtools.logextract.LogExtractService;
import com.devtools.logextract.LogFormat;
import com.devtools.logextract.LogLevel;

class LogExtractServiceTest {

    private LogExtractService service;

    @BeforeEach
    void setUp() {
        service = new LogExtractService();
    }

    @Test
    void testLog4jFormatExtraction() {
        String logLine = "2024-01-15 10:30:45 INFO [main] com.example.Application - Server started on port 8080";
        LogExtractResult result = service.extract(new LogExtractRequest(logLine, LogFormat.AUTO, "UTC"));

        assertTrue(result.matched());
        assertEquals(LogFormat.LOG4J, result.detectedFormat());
        assertEquals(LogLevel.INFO, result.level());
        assertNotNull(result.timestamp());
        assertEquals("2024-01-15 10:30:45", result.timestampRaw());
        assertEquals("Server started on port 8080", result.message());
        assertEquals("com.example.Application", result.logger());
        assertEquals("main", result.thread());
    }

    @Test
    void testLog4jFormatWithMillis() {
        String logLine = "2024-01-15 10:30:45.123 DEBUG [http-nio-8080-exec-1] com.example.Controller - Processing request";
        LogExtractResult result = service.extract(new LogExtractRequest(logLine, LogFormat.AUTO, "UTC"));

        assertTrue(result.matched());
        assertEquals(LogFormat.LOG4J, result.detectedFormat());
        assertEquals(LogLevel.DEBUG, result.level());
        assertEquals("Processing request", result.message());
    }

    @Test
    void testLogbackFormatExtraction() {
        String logLine = "2024-01-15 10:30:45.123 ERROR 12345 --- [task-scheduler-1] com.example.Service : Failed to process task";
        LogExtractResult result = service.extract(new LogExtractRequest(logLine, LogFormat.AUTO, "UTC"));

        assertTrue(result.matched());
        assertEquals(LogFormat.LOGBACK, result.detectedFormat());
        assertEquals(LogLevel.ERROR, result.level());
        assertEquals("Failed to process task", result.message());
        assertEquals("com.example.Service", result.logger());
        assertEquals("task-scheduler-1", result.thread());
    }

    @Test
    void testJsonFormatExtraction() {
        String logLine = "{\"timestamp\":\"2024-01-15T10:30:45.123Z\",\"level\":\"WARN\",\"message\":\"High memory usage\",\"logger\":\"com.example.Monitor\"}";
        LogExtractResult result = service.extract(new LogExtractRequest(logLine, LogFormat.AUTO, "UTC"));

        assertTrue(result.matched());
        assertEquals(LogFormat.JSON, result.detectedFormat());
        assertEquals(LogLevel.WARN, result.level());
        assertNotNull(result.timestamp());
        assertEquals("High memory usage", result.message());
        assertEquals("com.example.Monitor", result.logger());
    }

    @Test
    void testNginxFormatExtraction() {
        String logLine = "192.168.1.100 - - [15/Jan/2024:10:30:45 +0000] \"GET /api/users HTTP/1.1\" 200 1234";
        LogExtractResult result = service.extract(new LogExtractRequest(logLine, LogFormat.AUTO, "UTC"));

        assertTrue(result.matched());
        assertEquals(LogFormat.NGINX, result.detectedFormat());
        assertEquals(LogLevel.INFO, result.level());
        assertEquals("nginx", result.logger());
    }

    @Test
    void testNginxErrorLevel() {
        String logLine = "10.0.0.1 - - [15/Jan/2024:10:30:45 +0000] \"POST /api/data HTTP/1.1\" 500 567";
        LogExtractResult result = service.extract(new LogExtractRequest(logLine, LogFormat.AUTO, "UTC"));

        assertTrue(result.matched());
        assertEquals(LogFormat.NGINX, result.detectedFormat());
        assertEquals(LogLevel.ERROR, result.level());
    }

    @Test
    void testGoZapFormatExtraction() {
        String logLine = "{\"level\":\"info\",\"ts\":1705314645.123456,\"msg\":\"Application started\",\"logger\":\"main\"}";
        LogExtractResult result = service.extract(new LogExtractRequest(logLine, LogFormat.AUTO, "UTC"));

        assertTrue(result.matched());
        assertEquals(LogFormat.GOLANG_ZAP, result.detectedFormat());
        assertEquals(LogLevel.INFO, result.level());
        assertNotNull(result.timestamp());
        assertEquals("Application started", result.message());
    }

    @Test
    void testLevelAliasesNormalization() {
        LogExtractResult infResult = service.extract(new LogExtractRequest(
                "2024-01-15 10:30:45 inf [main] Test - message", LogFormat.AUTO, "UTC"));
        assertEquals(LogLevel.INFO, infResult.level());

        LogExtractResult warnResult = service.extract(new LogExtractRequest(
                "2024-01-15 10:30:45 WARNING [main] Test - message", LogFormat.AUTO, "UTC"));
        assertEquals(LogLevel.WARN, warnResult.level());

        LogExtractResult errResult = service.extract(new LogExtractRequest(
                "2024-01-15 10:30:45 err [main] Test - message", LogFormat.AUTO, "UTC"));
        assertEquals(LogLevel.ERROR, errResult.level());
    }

    @Test
    void testMalformedLineReturnsNoMatch() {
        String logLine = "This is just some random text that does not match any log format";
        LogExtractResult result = service.extract(new LogExtractRequest(logLine, LogFormat.AUTO, "UTC"));

        assertFalse(result.matched());
        assertEquals(LogLevel.UNKNOWN, result.level());
        assertNull(result.detectedFormat());
        assertNull(result.timestamp());
        assertEquals("NO_MATCH", result.errorCode());
    }

    @Test
    void testEmptyLineReturnsNoMatch() {
        LogExtractResult result = service.extract(new LogExtractRequest("", LogFormat.AUTO, "UTC"));

        assertFalse(result.matched());
        assertEquals(LogLevel.UNKNOWN, result.level());
        assertEquals("NO_MATCH", result.errorCode());
    }

    @Test
    void testNullInputThrowsException() {
        LogExtractException e = assertThrows(LogExtractException.class,
                () -> service.extract(new LogExtractRequest(null, LogFormat.AUTO, "UTC")));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testTooLongLineThrowsException() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 9000; i++) {
            sb.append('a');
        }
        LogExtractException e = assertThrows(LogExtractException.class,
                () -> service.extract(new LogExtractRequest(sb.toString(), LogFormat.AUTO, "UTC")));
        assertEquals("LINE_TOO_LONG", e.getErrorCode());
    }

    @Test
    void testInvalidTimezoneThrowsException() {
        String logLine = "2024-01-15 10:30:45 INFO [main] Test - message";
        LogExtractException e = assertThrows(LogExtractException.class,
                () -> service.extract(new LogExtractRequest(logLine, LogFormat.AUTO, "Invalid/Timezone")));
        assertEquals("INVALID_TIMEZONE", e.getErrorCode());
    }

    @Test
    void testSpecificFormatDetection() {
        String logbackLine = "2024-01-15 10:30:45.123 INFO 123 --- [main] Test : message";
        LogExtractResult result = service.extract(new LogExtractRequest(logbackLine, LogFormat.LOGBACK, "UTC"));

        assertTrue(result.matched());
        assertEquals(LogFormat.LOGBACK, result.detectedFormat());
    }

    @Test
    void testTimezoneHandling() {
        String logLine = "2024-01-15 18:30:45 INFO [main] Test - message";
        LogExtractResult shanghaiResult = service.extract(
                new LogExtractRequest(logLine, LogFormat.LOG4J, "Asia/Shanghai"));
        LogExtractResult utcResult = service.extract(
                new LogExtractRequest(logLine, LogFormat.LOG4J, "UTC"));

        assertTrue(shanghaiResult.matched());
        assertTrue(utcResult.matched());
        assertNotEquals(shanghaiResult.timestamp(), utcResult.timestamp());
    }

    @Test
    void testUnknownLevel() {
        String logLine = "{\"level\":\"CUSTOM_LEVEL\",\"timestamp\":\"2024-01-15T10:30:45Z\",\"message\":\"test\"}";
        LogExtractResult result = service.extract(new LogExtractRequest(logLine, LogFormat.JSON, "UTC"));

        assertTrue(result.matched());
        assertEquals(LogLevel.UNKNOWN, result.level());
    }

    @Test
    void testLimitsContract() {
        assertEquals(8192, LogExtractService.getMaxLineLength());
        assertEquals(100, LogExtractService.getMaxBatchSize());
        assertEquals(10000, LogExtractService.getMaxBatchLengthProduct());
        assertEquals("UTC", LogExtractService.getDefaultTimezone());
    }

    @Test
    void testLevelAliasesContract() {
        assertTrue(LogExtractService.getLevelAliases().containsKey("TRACE"));
        assertTrue(LogExtractService.getLevelAliases().containsKey("debug"));
        assertTrue(LogExtractService.getLevelAliases().containsKey("ERR"));
        assertTrue(LogExtractService.getLevelAliases().containsKey("fatal"));
    }

    @Test
    void testLogLevelEnumValues() {
        assertEquals(8, LogLevel.values().length);
        assertNotNull(LogLevel.TRACE);
        assertNotNull(LogLevel.DEBUG);
        assertNotNull(LogLevel.INFO);
        assertNotNull(LogLevel.WARN);
        assertNotNull(LogLevel.ERROR);
        assertNotNull(LogLevel.FATAL);
        assertNotNull(LogLevel.UNKNOWN);
    }

    @Test
    void testLogFormatEnumValues() {
        assertEquals(6, LogFormat.values().length);
        assertNotNull(LogFormat.LOG4J);
        assertNotNull(LogFormat.LOGBACK);
        assertNotNull(LogFormat.JSON);
        assertNotNull(LogFormat.NGINX);
        assertNotNull(LogFormat.GOLANG_ZAP);
        assertNotNull(LogFormat.AUTO);
    }
}
