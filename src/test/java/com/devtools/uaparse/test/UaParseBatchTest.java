package com.devtools.uaparse.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.uaparse.UaBatchParseRequest;
import com.devtools.uaparse.UaBatchParseResult;
import com.devtools.uaparse.UaParseException;
import com.devtools.uaparse.UaParseService;

class UaParseBatchTest {

    private UaParseService service;

    @BeforeEach
    void setUp() {
        service = new UaParseService();
    }

    @Test
    void testBatchParseAllSuccess() {
        List<String> uas = Arrays.asList(
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Firefox/119.0",
                "Mozilla/5.0 (iPhone; CPU iPhone OS 17_2 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.2 Mobile/15E148 Safari/604.1"
        );

        UaBatchParseRequest request = new UaBatchParseRequest(uas, false);
        UaBatchParseResult result = service.batchParse(request);

        assertTrue(result.allSuccess());
        assertEquals(3, result.totalCount());
        assertEquals(3, result.successCount());
        assertEquals(0, result.failureCount());
        assertEquals(3, result.items().size());

        assertEquals(0, result.items().get(0).index());
        assertTrue(result.items().get(0).success());
        assertNotNull(result.items().get(0).result());
        assertEquals("Chrome", result.items().get(0).result().browserFamily());

        assertEquals(1, result.items().get(1).index());
        assertTrue(result.items().get(1).success());
        assertEquals("Firefox", result.items().get(1).result().browserFamily());

        assertEquals(2, result.items().get(2).index());
        assertTrue(result.items().get(2).success());
        assertEquals("Safari", result.items().get(2).result().browserFamily());
    }

    @Test
    void testBatchParseOrderPreserved() {
        List<String> uas = Arrays.asList(
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
                "Mozilla/5.0 (iPhone; CPU iPhone OS 17_2 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.2 Mobile/15E148 Safari/604.1",
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Firefox/119.0"
        );

        UaBatchParseRequest request = new UaBatchParseRequest(uas, false);
        UaBatchParseResult result = service.batchParse(request);

        assertEquals("Chrome", result.items().get(0).result().browserFamily());
        assertEquals("Safari", result.items().get(1).result().browserFamily());
        assertEquals("Firefox", result.items().get(2).result().browserFamily());

        for (int i = 0; i < result.items().size(); i++) {
            assertEquals(i, result.items().get(i).index());
        }
    }

    @Test
    void testBatchParsePartialFailureFailFast() {
        List<String> uas = Arrays.asList(
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
                "",
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Firefox/119.0"
        );

        UaBatchParseRequest request = new UaBatchParseRequest(uas, true);
        UaBatchParseResult result = service.batchParse(request);

        assertFalse(result.allSuccess());
        assertEquals(3, result.totalCount());
        assertEquals(1, result.successCount());
        assertEquals(1, result.failureCount());
        assertEquals(3, result.items().size());

        assertTrue(result.items().get(0).success());
        assertFalse(result.items().get(1).success());
        assertEquals("EMPTY_INPUT", result.items().get(1).errorCode());
        assertFalse(result.items().get(2).success());
        assertEquals("NOT_PROCESSED", result.items().get(2).errorCode());
    }

    @Test
    void testBatchParsePartialFailureContinue() {
        List<String> uas = Arrays.asList(
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
                "",
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Firefox/119.0"
        );

        UaBatchParseRequest request = new UaBatchParseRequest(uas, false);
        UaBatchParseResult result = service.batchParse(request);

        assertFalse(result.allSuccess());
        assertEquals(3, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(1, result.failureCount());
        assertEquals(3, result.items().size());

        assertTrue(result.items().get(0).success());
        assertFalse(result.items().get(1).success());
        assertEquals("EMPTY_INPUT", result.items().get(1).errorCode());
        assertTrue(result.items().get(2).success());
        assertEquals("Firefox", result.items().get(2).result().browserFamily());
    }

    @Test
    void testBatchParseNullRequest() {
        UaParseException e = assertThrows(UaParseException.class, () -> service.batchParse(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testBatchParseNullList() {
        UaBatchParseRequest request = new UaBatchParseRequest(null, false);
        UaParseException e = assertThrows(UaParseException.class, () -> service.batchParse(request));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testBatchParseEmptyList() {
        List<String> uas = Arrays.asList();
        UaBatchParseRequest request = new UaBatchParseRequest(uas, false);
        UaBatchParseResult result = service.batchParse(request);

        assertTrue(result.allSuccess());
        assertEquals(0, result.totalCount());
        assertEquals(0, result.successCount());
        assertEquals(0, result.failureCount());
        assertTrue(result.items().isEmpty());
    }

    @Test
    void testBatchParseWithNullItemFailFast() {
        List<String> uas = Arrays.asList(
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
                null,
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Firefox/119.0"
        );

        UaBatchParseRequest request = new UaBatchParseRequest(uas, true);
        UaBatchParseResult result = service.batchParse(request);

        assertFalse(result.allSuccess());
        assertEquals(1, result.successCount());
        assertEquals(1, result.failureCount());
        assertEquals("NULL_INPUT", result.items().get(1).errorCode());
    }

    @Test
    void testBatchParseWithNullItemContinue() {
        List<String> uas = Arrays.asList(
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
                null,
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Firefox/119.0"
        );

        UaBatchParseRequest request = new UaBatchParseRequest(uas, false);
        UaBatchParseResult result = service.batchParse(request);

        assertFalse(result.allSuccess());
        assertEquals(2, result.successCount());
        assertEquals(1, result.failureCount());
        assertTrue(result.items().get(2).success());
    }

    @Test
    void testBatchParseFailFastDefault() {
        List<String> uas = Arrays.asList(
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
                "",
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Firefox/119.0"
        );

        UaBatchParseRequest request = new UaBatchParseRequest(uas, null);
        UaBatchParseResult result = service.batchParse(request);

        assertFalse(result.allSuccess());
        assertEquals(1, result.successCount());
        assertEquals(1, result.failureCount());
        assertFalse(result.items().get(2).success());
    }

    @Test
    void testBatchParseTooLarge() {
        List<String> uas = Arrays.asList(new String[101]);
        UaBatchParseRequest request = new UaBatchParseRequest(uas, false);

        UaParseException e = assertThrows(UaParseException.class, () -> service.batchParse(request));
        assertEquals("BATCH_TOO_LARGE", e.getErrorCode());
    }

    @Test
    void testBatchParseTotalLengthExceeded() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 1000; i++) {
            sb.append('a');
        }
        String longItem = sb.toString();

        List<String> uas = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            uas.add(longItem);
        }

        UaBatchParseRequest request = new UaBatchParseRequest(uas, false);

        UaParseException e = assertThrows(UaParseException.class, () -> service.batchParse(request));
        assertEquals("BATCH_PRODUCT_EXCEEDED", e.getErrorCode());
    }

    @Test
    void testBatchParseSingleItemTooLong() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 1025; i++) {
            sb.append('a');
        }
        String tooLong = sb.toString();

        List<String> uas = Arrays.asList(
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
                tooLong,
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Firefox/119.0"
        );

        UaBatchParseRequest request = new UaBatchParseRequest(uas, false);
        UaBatchParseResult result = service.batchParse(request);

        assertFalse(result.allSuccess());
        assertEquals(2, result.successCount());
        assertEquals(1, result.failureCount());
        assertEquals("INPUT_TOO_LONG", result.items().get(1).errorCode());
    }
}
