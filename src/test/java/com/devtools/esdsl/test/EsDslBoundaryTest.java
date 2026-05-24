package com.devtools.esdsl.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.esdsl.EsDslApiRequest;
import com.devtools.esdsl.EsDslException;
import com.devtools.esdsl.EsDslLimits;
import com.devtools.esdsl.EsDslService;

class EsDslBoundaryTest {

    private final EsDslService service = new EsDslService();

    @Test
    void testBatchPartialFailure() {
        String validDsl = """
                {"query":{"match_all":{}}}
                """;
        String invalidDsl = "not json";
        List<EsDslApiRequest> items = List.of(
                EsDslApiRequest.fromStringDsl("dsl-0", validDsl, false, true),
                EsDslApiRequest.fromStringDsl("dsl-1", invalidDsl, false, true),
                EsDslApiRequest.fromStringDsl("dsl-2", validDsl, false, true)
        );
        var result = service.summarizeBatch(items);
        assertEquals(3, result.results().size());
        assertNotNull(result.results().get(0));
        assertNull(result.results().get(1));
        assertNotNull(result.results().get(2));
        assertEquals(1, result.partialFailures().size());
        assertEquals(1, result.partialFailures().get(0).index());
        assertEquals("INVALID_JSON", result.partialFailures().get(0).errorCode());
    }

    @Test
    void testBatchTooLargeThrowsException() {
        List<EsDslApiRequest> items = java.util.Collections.nCopies(
                EsDslLimits.MAX_BATCH_ITEMS + 1,
                EsDslApiRequest.fromStringDsl("x", "{}", false, true)
        );
        EsDslException ex = assertThrows(EsDslException.class, () -> service.summarizeBatch(items));
        assertEquals(EsDslException.ErrorCode.SIZE_REJECTED, ex.getErrorCode());
    }

    @Test
    void testBatchWithNullItem() {
        List<EsDslApiRequest> items = new ArrayList<>();
        items.add(EsDslApiRequest.fromStringDsl("ok", "{\"query\":{\"match_all\":{}}}", false, true));
        items.add(null);
        var result = service.summarizeBatch(items);
        assertEquals(2, result.results().size());
        assertNotNull(result.results().get(0));
        assertNull(result.results().get(1));
        assertEquals(1, result.partialFailures().size());
        assertEquals(1, result.partialFailures().get(0).index());
    }

    @Test
    void testDslTooLargeThrowsException() {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"query\":{\"bool\":{\"must\":[");
        for (int i = 0; i < 10000; i++) {
            if (i > 0) sb.append(",");
            sb.append("{\"term\":{\"f").append(i).append("\":\"v").append(i).append("\"}}");
        }
        sb.append("]}}}");
        String largeDsl = sb.toString();
        assertTrue(largeDsl.getBytes().length > EsDslLimits.MAX_DSL_BYTES);
        EsDslException ex = assertThrows(EsDslException.class, () ->
                service.summarize("large", largeDsl, false, true));
        assertEquals(EsDslException.ErrorCode.SIZE_REJECTED, ex.getErrorCode());
    }

    @Test
    void testDepthExceededThrowsException() {
        StringBuilder sb = new StringBuilder();
        sb.append("{");
        for (int i = 0; i < EsDslLimits.MAX_NESTING_DEPTH + 10; i++) {
            sb.append("\"nested\":{");
        }
        sb.append("\"leaf\":\"value\"");
        for (int i = 0; i < EsDslLimits.MAX_NESTING_DEPTH + 10; i++) {
            sb.append("}");
        }
        sb.append("}");
        String deepDsl = sb.toString();
        EsDslException ex = assertThrows(EsDslException.class, () ->
                service.summarize("deep", deepDsl, false, true));
        assertEquals(EsDslException.ErrorCode.DEPTH_EXCEEDED, ex.getErrorCode());
    }

    @Test
    void testMaxDepthAllowed() {
        String shallowDsl = """
                {
                  "query": {
                    "bool": {
                      "filter": [
                        { "match_all": {} }
                      ]
                    }
                  }
                }
                """;
        var result = service.summarize("shallow", shallowDsl, false, true);
        assertTrue(result.success());
    }

    @Test
    void testWildcardWarningCanBeDisabled() {
        String dsl = """
                {"query":{"wildcard":{"title":"test*"}}}
                """;
        var result = service.summarize("wc", dsl, false, false);
        var wildcardWitness = result.riskWitnesses().stream()
                .filter(w -> "WILDCARD_QUERY".equals(w.type()))
                .findFirst();
        assertFalse(wildcardWitness.isPresent());
    }

    @Test
    void testSortAndSourceDetected() {
        String dsl = """
                {
                  "query": {"match_all": {}},
                  "sort": [{"date": "desc"}],
                  "_source": ["title", "date"]
                }
                """;
        var result = service.summarize("sort-src", dsl, false, true);
        assertTrue(result.topLevelStructure().hasSort());
        assertTrue(result.topLevelStructure().hasSource());
    }

    @Test
    void testNestedQueryDetected() {
        String dsl = """
                {
                  "query": {
                    "nested": {
                      "path": "comments",
                      "query": {"match": {"comments.text": "hello"}}}}
                  }
                }
                """;
        var result = service.summarize("nested-q", dsl, false, true);
        var nestedDiag = result.diagnostics().stream()
                .filter(d -> "NESTED_QUERY".equals(d.code()))
                .findFirst();
        assertTrue(nestedDiag.isPresent());
    }

    @Test
    void testFuzzyInfoDetected() {
        String dsl = """
                {"query":{"fuzzy":{"title":"test"}}}
                """;
        var result = service.summarize("fuzzy", dsl, false, true);
        var fuzzyDiag = result.diagnostics().stream()
                .filter(d -> "FUZZY_QUERY".equals(d.code()))
                .findFirst();
        assertTrue(fuzzyDiag.isPresent());
    }

    @Test
    void testPaginationValuesCaptured() {
        String dsl = """
                {"from":50,"size":25,"query":{"match_all":{}}}
                """;
        var result = service.summarize("page", dsl, false, true);
        assertTrue(result.paginationInfo().hasFrom());
        assertTrue(result.paginationInfo().hasSize());
        assertEquals(Integer.valueOf(50), result.paginationInfo().fromValue());
        assertEquals(Integer.valueOf(25), result.paginationInfo().sizeValue());
    }

    @Test
    void testBatchAllSuccess() {
        String dsl = "{\"query\":{\"match_all\":{}}}";
        List<EsDslApiRequest> items = List.of(
                EsDslApiRequest.fromStringDsl("a", dsl, false, true),
                EsDslApiRequest.fromStringDsl("b", dsl, false, true)
        );
        var result = service.summarizeBatch(items);
        assertEquals(2, result.results().size());
        assertNotNull(result.results().get(0));
        assertNotNull(result.results().get(1));
        assertEquals(0, result.partialFailures().size());
    }
}
