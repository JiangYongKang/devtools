package com.devtools.unicodequery.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.unicodequery.UnicodeBatchQueryRequest;
import com.devtools.unicodequery.UnicodeBatchQueryResult;
import com.devtools.unicodequery.UnicodeQueryException;
import com.devtools.unicodequery.UnicodeQueryRequest;
import com.devtools.unicodequery.UnicodeQueryService;

class UnicodeQueryServiceErrorTest {

    private UnicodeQueryService service;

    @BeforeEach
    void setUp() {
        service = new UnicodeQueryService();
    }

    @Test
    void testInvalidCodepointNegative() {
        UnicodeQueryException e = assertThrows(UnicodeQueryException.class, () -> service.queryByCodepoint(-1));
        assertEquals("INVALID_CODEPOINT", e.getErrorCode());
    }

    @Test
    void testInvalidCodepointTooLarge() {
        UnicodeQueryException e = assertThrows(UnicodeQueryException.class, () -> service.queryByCodepoint(0x110000));
        assertEquals("INVALID_CODEPOINT", e.getErrorCode());
    }

    @Test
    void testSurrogateCodepointDirectQuery() {
        UnicodeQueryException e = assertThrows(UnicodeQueryException.class, () -> service.queryByCodepoint(0xD800));
        assertEquals("SURROGATE_CODEPOINT", e.getErrorCode());
    }

    @Test
    void testSurrogateCodepointHighRange() {
        UnicodeQueryException e = assertThrows(UnicodeQueryException.class, () -> service.queryByCodepoint(0xDFFF));
        assertEquals("SURROGATE_CODEPOINT", e.getErrorCode());
    }

    @Test
    void testInvalidHighSurrogate() {
        UnicodeQueryException e = assertThrows(UnicodeQueryException.class, () -> service.queryBySurrogatePair(0x0041, 0xDC00));
        assertEquals("HIGH_SURROGATE_EXPECTED", e.getErrorCode());
    }

    @Test
    void testInvalidLowSurrogate() {
        UnicodeQueryException e = assertThrows(UnicodeQueryException.class, () -> service.queryBySurrogatePair(0xD800, 0x0041));
        assertEquals("LOW_SURROGATE_EXPECTED", e.getErrorCode());
    }

    @Test
    void testQueryByCharacterNull() {
        UnicodeQueryException e = assertThrows(UnicodeQueryException.class, () -> service.queryByCharacter(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testQueryByCharacterEmpty() {
        UnicodeQueryException e = assertThrows(UnicodeQueryException.class, () -> service.queryByCharacter(""));
        assertEquals("EMPTY_STRING", e.getErrorCode());
    }

    @Test
    void testQueryByCharacterMultipleBasicChars() {
        UnicodeQueryException e = assertThrows(UnicodeQueryException.class, () -> service.queryByCharacter("AB"));
        assertEquals("EMPTY_STRING", e.getErrorCode());
    }

    @Test
    void testDecomposeStringNull() {
        UnicodeQueryException e = assertThrows(UnicodeQueryException.class, () -> service.decomposeString(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testDecomposeStringEmpty() {
        UnicodeQueryException e = assertThrows(UnicodeQueryException.class, () -> service.decomposeString(""));
        assertEquals("EMPTY_STRING", e.getErrorCode());
    }

    @Test
    void testDecomposeStringTooLong() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 1001; i++) {
            sb.append("A");
        }
        UnicodeQueryException e = assertThrows(UnicodeQueryException.class, () -> service.decomposeString(sb.toString()));
        assertEquals("STRING_TOO_LONG", e.getErrorCode());
    }

    @Test
    void testSearchByNameNull() {
        UnicodeQueryException e = assertThrows(UnicodeQueryException.class, () -> service.searchByName(null, false, 10));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testSearchByNameBlank() {
        UnicodeQueryException e = assertThrows(UnicodeQueryException.class, () -> service.searchByName("   ", false, 10));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testSearchByNameTooLong() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 201; i++) {
            sb.append("A");
        }
        UnicodeQueryException e = assertThrows(UnicodeQueryException.class, () -> service.searchByName(sb.toString(), false, 10));
        assertEquals("NAME_FRAGMENT_TOO_LONG", e.getErrorCode());
    }

    @Test
    void testSearchByNameMaxResultsZero() {
        UnicodeQueryException e = assertThrows(UnicodeQueryException.class, () -> service.searchByName("ARROW", false, 0));
        assertEquals("MAX_RESULTS_INVALID", e.getErrorCode());
    }

    @Test
    void testSearchByNameMaxResultsTooLarge() {
        UnicodeQueryException e = assertThrows(UnicodeQueryException.class, () -> service.searchByName("ARROW", false, 501));
        assertEquals("MAX_RESULTS_INVALID", e.getErrorCode());
    }

    @Test
    void testExecuteQueryNullRequest() {
        UnicodeQueryException e = assertThrows(UnicodeQueryException.class, () -> service.executeQuery(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testExecuteQueryNullQueryType() {
        UnicodeQueryRequest request = new UnicodeQueryRequest(
                null, null, 65, null, null, null, false, 10
        );
        UnicodeQueryException e = assertThrows(UnicodeQueryException.class, () -> service.executeQuery(request));
        assertEquals("INVALID_QUERY_TYPE", e.getErrorCode());
    }

    @Test
    void testExecuteQueryMissingCodepoint() {
        UnicodeQueryRequest request = new UnicodeQueryRequest(
                UnicodeQueryRequest.QueryType.CODEPOINT,
                null, null, null, null, null, false, 10
        );
        UnicodeQueryException e = assertThrows(UnicodeQueryException.class, () -> service.executeQuery(request));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testBatchQueryNullRequest() {
        UnicodeQueryException e = assertThrows(UnicodeQueryException.class, () -> service.executeBatchQuery(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testBatchQueryNullItems() {
        UnicodeBatchQueryRequest request = new UnicodeBatchQueryRequest(null, false);
        UnicodeQueryException e = assertThrows(UnicodeQueryException.class, () -> service.executeBatchQuery(request));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testBatchQueryTooLarge() {
        List<UnicodeQueryRequest> items = new ArrayList<>();
        for (int i = 0; i < 101; i++) {
            items.add(new UnicodeQueryRequest(
                    UnicodeQueryRequest.QueryType.CODEPOINT,
                    null, 65, null, null, null, false, 10
            ));
        }
        UnicodeBatchQueryRequest request = new UnicodeBatchQueryRequest(items, false);
        UnicodeQueryException e = assertThrows(UnicodeQueryException.class, () -> service.executeBatchQuery(request));
        assertEquals("BATCH_TOO_LARGE", e.getErrorCode());
    }

    @Test
    void testBatchQueryProductExceeded() {
        List<UnicodeQueryRequest> items = new ArrayList<>();
        StringBuilder longString = new StringBuilder();
        for (int i = 0; i < 100; i++) {
            longString.append("AAAAAAAAAA");
        }
        for (int i = 0; i < 60; i++) {
            items.add(new UnicodeQueryRequest(
                    UnicodeQueryRequest.QueryType.CHARACTER,
                    longString.toString(), null, null, null, null, false, 10
            ));
        }
        UnicodeBatchQueryRequest request = new UnicodeBatchQueryRequest(items, false);
        UnicodeQueryException e = assertThrows(UnicodeQueryException.class, () -> service.executeBatchQuery(request));
        assertEquals("BATCH_PRODUCT_EXCEEDED", e.getErrorCode());
    }

    @Test
    void testBatchQueryFailFast() {
        List<UnicodeQueryRequest> items = new ArrayList<>();
        items.add(new UnicodeQueryRequest(
                UnicodeQueryRequest.QueryType.CODEPOINT,
                null, 65, null, null, null, false, 10
        ));
        items.add(new UnicodeQueryRequest(
                UnicodeQueryRequest.QueryType.CODEPOINT,
                null, -1, null, null, null, false, 10
        ));
        items.add(new UnicodeQueryRequest(
                UnicodeQueryRequest.QueryType.CODEPOINT,
                null, 66, null, null, null, false, 10
        ));
        
        UnicodeBatchQueryRequest request = new UnicodeBatchQueryRequest(items, true);
        UnicodeBatchQueryResult result = service.executeBatchQuery(request);
        
        assertEquals(3, result.totalCount());
        assertEquals(1, result.successCount());
        assertEquals(1, result.failureCount());
        assertEquals(2, result.items().size());
    }

    @Test
    void testBatchQueryContinueOnError() {
        List<UnicodeQueryRequest> items = new ArrayList<>();
        items.add(new UnicodeQueryRequest(
                UnicodeQueryRequest.QueryType.CODEPOINT,
                null, 65, null, null, null, false, 10
        ));
        items.add(new UnicodeQueryRequest(
                UnicodeQueryRequest.QueryType.CODEPOINT,
                null, -1, null, null, null, false, 10
        ));
        items.add(new UnicodeQueryRequest(
                UnicodeQueryRequest.QueryType.CODEPOINT,
                null, 66, null, null, null, false, 10
        ));
        
        UnicodeBatchQueryRequest request = new UnicodeBatchQueryRequest(items, false);
        UnicodeBatchQueryResult result = service.executeBatchQuery(request);
        
        assertEquals(3, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(1, result.failureCount());
        assertEquals(3, result.items().size());
        assertTrue(result.items().get(1).errorCode().equals("INVALID_CODEPOINT"));
    }

    @Test
    void testInvalidCodepointVsSurrogateSemanticDifference() {
        UnicodeQueryException invalidError = assertThrows(UnicodeQueryException.class, () -> service.queryByCodepoint(-1));
        UnicodeQueryException surrogateError = assertThrows(UnicodeQueryException.class, () -> service.queryByCodepoint(0xD800));
        
        assertNotEquals(invalidError.getErrorCode(), surrogateError.getErrorCode());
        assertEquals("INVALID_CODEPOINT", invalidError.getErrorCode());
        assertEquals("SURROGATE_CODEPOINT", surrogateError.getErrorCode());
    }

    @Test
    void testErrorDetailPresent() {
        UnicodeQueryException e = assertThrows(UnicodeQueryException.class, () -> service.queryByCodepoint(-1));
        assertNotNull(e.getErrorDetail());
        assertFalse(e.getErrorDetail().isEmpty());
    }
}
