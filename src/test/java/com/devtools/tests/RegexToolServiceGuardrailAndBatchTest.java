package com.devtools.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.regex.BatchRegexMatchRequest;
import com.devtools.regex.BatchRegexMatchResult;
import com.devtools.regex.GuardrailConfig;
import com.devtools.regex.MatchMode;
import com.devtools.regex.RegexMatchRequest;
import com.devtools.regex.RegexToolException;
import com.devtools.regex.RegexToolService;

class RegexToolServiceGuardrailAndBatchTest {

    private RegexToolService service;

    @BeforeEach
    void setUp() {
        service = new RegexToolService();
    }

    @Test
    void testTimeoutGuardrail() {
        GuardrailConfig config = GuardrailConfig.defaultConfig().withTimeoutMs(30);
        
        String pattern = "((((a)+)+)+)+b";
        String input = "a".repeat(40);
        
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input(input)
                .pattern(pattern)
                .guardrailConfig(config)
                .build();
        
        RegexToolException exception = assertThrows(RegexToolException.class,
                () -> service.match(request));
        assertEquals("MATCH_TIMEOUT", exception.getErrorCode());
    }

    @Test
    void testNormalMatchDoesNotTimeout() {
        GuardrailConfig config = GuardrailConfig.defaultConfig().withTimeoutMs(1000);
        
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("hello world")
                .pattern("hello")
                .guardrailConfig(config)
                .build();
        
        var result = service.match(request);
        assertTrue(result.matched());
    }

    @Test
    void testDefaultConfig() {
        GuardrailConfig config = GuardrailConfig.defaultConfig();
        assertEquals(500, config.timeoutMs());
        assertEquals(1_000_000, config.maxInputLength());
        assertEquals(10_000, config.maxPatternLength());
        assertEquals(10_000, config.maxMatches());
        assertEquals(100, config.maxCaptureGroups());
    }

    @Test
    void testStrictConfig() {
        GuardrailConfig config = GuardrailConfig.strictConfig();
        assertEquals(100, config.timeoutMs());
        assertEquals(10_000, config.maxInputLength());
        assertEquals(1_000, config.maxPatternLength());
        assertEquals(100, config.maxMatches());
        assertEquals(10, config.maxCaptureGroups());
    }

    @Test
    void testLenientConfig() {
        GuardrailConfig config = GuardrailConfig.lenientConfig();
        assertEquals(5_000, config.timeoutMs());
        assertEquals(10_000_000, config.maxInputLength());
        assertEquals(100_000, config.maxPatternLength());
        assertEquals(100_000, config.maxMatches());
        assertEquals(1_000, config.maxCaptureGroups());
    }

    @Test
    void testGuardrailConfigWithMethods() {
        GuardrailConfig config = GuardrailConfig.defaultConfig()
                .withTimeoutMs(200)
                .withMaxInputLength(5000)
                .withMaxPatternLength(500)
                .withMaxMatches(50)
                .withMaxCaptureGroups(5);
        
        assertEquals(200, config.timeoutMs());
        assertEquals(5000, config.maxInputLength());
        assertEquals(500, config.maxPatternLength());
        assertEquals(50, config.maxMatches());
        assertEquals(5, config.maxCaptureGroups());
    }

    @Test
    void testBatchMatchAllSuccess() {
        List<RegexMatchRequest> items = new ArrayList<>();
        items.add(RegexMatchRequest.builder().input("hello world").pattern("hello").build());
        items.add(RegexMatchRequest.builder().input("abc123").pattern("\\d+").build());
        items.add(RegexMatchRequest.builder().input("test").pattern("test").build());
        
        BatchRegexMatchRequest batch = BatchRegexMatchRequest.of(items, false);
        BatchRegexMatchResult result = service.batchMatch(batch);
        
        assertTrue(result.allSuccess());
        assertEquals(3, result.totalItems());
        assertEquals(3, result.successCount());
        assertEquals(0, result.failureCount());
    }

    @Test
    void testBatchMatchPartialFailureContinue() {
        List<RegexMatchRequest> items = new ArrayList<>();
        items.add(RegexMatchRequest.builder().input("hello").pattern("hello").build());
        items.add(RegexMatchRequest.builder().input("test").pattern("[invalid").build());
        items.add(RegexMatchRequest.builder().input("world").pattern("world").build());
        
        BatchRegexMatchRequest batch = BatchRegexMatchRequest.of(items, false);
        BatchRegexMatchResult result = service.batchMatch(batch);
        
        assertFalse(result.allSuccess());
        assertEquals(3, result.totalItems());
        assertEquals(2, result.successCount());
        assertEquals(1, result.failureCount());
        
        assertTrue(result.items().get(0).success());
        assertFalse(result.items().get(1).success());
        assertEquals("INVALID_PATTERN", result.items().get(1).errorCode());
        assertTrue(result.items().get(2).success());
    }

    @Test
    void testBatchMatchFailFast() {
        List<RegexMatchRequest> items = new ArrayList<>();
        items.add(RegexMatchRequest.builder().input("hello").pattern("hello").build());
        items.add(RegexMatchRequest.builder().input("test").pattern("[invalid").build());
        items.add(RegexMatchRequest.builder().input("world").pattern("world").build());
        
        BatchRegexMatchRequest batch = BatchRegexMatchRequest.of(items, true);
        BatchRegexMatchResult result = service.batchMatch(batch);
        
        assertFalse(result.allSuccess());
        assertEquals(2, result.items().size());
        assertEquals(1, result.successCount());
        assertEquals(1, result.failureCount());
    }

    @Test
    void testBatchMatchEmptyList() {
        List<RegexMatchRequest> items = new ArrayList<>();
        BatchRegexMatchRequest batch = BatchRegexMatchRequest.of(items, false);
        BatchRegexMatchResult result = service.batchMatch(batch);
        
        assertTrue(result.allSuccess());
        assertEquals(0, result.totalItems());
        assertEquals(0, result.successCount());
        assertEquals(0, result.failureCount());
    }

    @Test
    void testBatchMatchNullRequest() {
        RegexToolException exception = assertThrows(RegexToolException.class,
                () -> service.batchMatch(null));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testBatchMatchNullItems() {
        BatchRegexMatchRequest batch = BatchRegexMatchRequest.of(null, false);
        RegexToolException exception = assertThrows(RegexToolException.class,
                () -> service.batchMatch(batch));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testBatchMatchOrderPreserved() {
        List<RegexMatchRequest> items = new ArrayList<>();
        items.add(RegexMatchRequest.builder().input("first").pattern("first").build());
        items.add(RegexMatchRequest.builder().input("second").pattern("second").build());
        items.add(RegexMatchRequest.builder().input("third").pattern("third").build());
        
        BatchRegexMatchRequest batch = BatchRegexMatchRequest.of(items, false);
        BatchRegexMatchResult result = service.batchMatch(batch);
        
        assertEquals("first", result.items().get(0).result().matches().get(0).value());
        assertEquals("second", result.items().get(1).result().matches().get(0).value());
        assertEquals("third", result.items().get(2).result().matches().get(0).value());
    }

    @Test
    void testBatchMatchDifferentModes() {
        List<RegexMatchRequest> items = new ArrayList<>();
        items.add(RegexMatchRequest.builder()
                .input("hello world")
                .pattern("hello")
                .matchMode(MatchMode.FIND)
                .build());
        items.add(RegexMatchRequest.builder()
                .input("hello")
                .pattern("hello")
                .matchMode(MatchMode.MATCHES)
                .build());
        items.add(RegexMatchRequest.builder()
                .input("hello world")
                .pattern("hello")
                .matchMode(MatchMode.LOOKING_AT)
                .build());
        
        BatchRegexMatchRequest batch = BatchRegexMatchRequest.of(items, false);
        BatchRegexMatchResult result = service.batchMatch(batch);
        
        assertTrue(result.allSuccess());
        assertEquals(3, result.successCount());
    }

    @Test
    void testNearLimitInput() {
        GuardrailConfig strict = GuardrailConfig.strictConfig();
        GuardrailConfig config = strict.withMaxMatches(strict.maxInputLength());
        String input = "a".repeat(strict.maxInputLength());
        
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input(input)
                .pattern("^a+$")
                .guardrailConfig(config)
                .matchMode(MatchMode.MATCHES)
                .build();
        
        var result = service.match(request);
        assertTrue(result.matched());
    }

    @Test
    void testBatchMatchResultStructure() {
        List<RegexMatchRequest> items = new ArrayList<>();
        items.add(RegexMatchRequest.builder().input("hello").pattern("hello").build());
        
        BatchRegexMatchRequest batch = BatchRegexMatchRequest.of(items, false);
        BatchRegexMatchResult result = service.batchMatch(batch);
        
        assertNotNull(result.items().get(0));
        assertEquals(0, result.items().get(0).index());
        assertTrue(result.items().get(0).success());
        assertNotNull(result.items().get(0).result());
    }
}
