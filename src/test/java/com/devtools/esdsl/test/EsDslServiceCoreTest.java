package com.devtools.esdsl.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.devtools.esdsl.EsDslException;
import com.devtools.esdsl.EsDslService;

class EsDslServiceCoreTest {

    private final EsDslService service = new EsDslService();

    @Test
    void testSummarizeSimpleMatchSuccess() {
        String dsl = """
                {
                  "query": {
                    "match": {
                      "title": "elasticsearch"
                    }
                  }
                }
                """;
        var result = service.summarize("test-001", dsl, false, true);
        assertEquals("test-001", result.dslId());
        assertTrue(result.success());
        assertTrue(result.topLevelStructure().hasQuery());
        assertFalse(result.topLevelStructure().hasAggs());
        assertTrue(result.totalNodes() > 0);
    }

    @Test
    void testSummarizeBoolWithMultipleClauses() {
        String dsl = """
                {
                  "query": {
                    "bool": {
                      "must": [
                        { "match": { "title": "search" } },
                        { "term": { "status": "published" } }
                      ],
                      "filter": [
                        { "range": { "date": { "gte": "2024-01-01" } } }
                      ],
                      "must_not": [
                        { "term": { "category": "draft" } }
                      ],
                      "should": [
                        { "match": { "tags": "java" } },
                        { "match": { "tags": "spring" } }
                      ]
                    }
                  }
                }
                """;
        var result = service.summarize("test-002", dsl, false, true);
        assertEquals(2, result.boolClauseCounts().mustCount());
        assertEquals(2, result.boolClauseCounts().shouldCount());
        assertEquals(1, result.boolClauseCounts().filterCount());
        assertEquals(1, result.boolClauseCounts().mustNotCount());
        assertTrue(result.boolClauseCounts().totalBoolClauses() > 0);
    }

    @Test
    void testSummarizeWithAggs() {
        String dsl = """
                {
                  "query": { "match_all": {} },
                  "aggs": {
                    "by_category": {
                      "terms": { "field": "category" },
                      "aggs": {
                        "avg_price": { "avg": { "field": "price" } }
                      }
                    },
                    "total_sales": { "sum": { "field": "amount" } }
                  }
                }
                """;
        var result = service.summarize("test-003", dsl, false, true);
        assertTrue(result.topLevelStructure().hasAggs());
        assertEquals(3, result.aggSummary().totalAggs());
        assertTrue(result.aggSummary().maxAggDepth() >= 1);
        assertTrue(result.aggSummary().aggTypes().contains("terms"));
        assertTrue(result.aggSummary().aggTypes().contains("avg"));
    }

    @Test
    void testScriptWarningDetected() {
        String dsl = """
                {
                  "query": {
                    "script": {
                      "script": "doc['price'].value > 100"
                    }
                  }
                }
                """;
        var result = service.summarize("test-script", dsl, false, true);
        var scriptWitness = result.riskWitnesses().stream()
                .filter(w -> "SCRIPT_QUERY".equals(w.type()))
                .findFirst();
        assertTrue(scriptWitness.isPresent());
        assertEquals("WARNING", scriptWitness.get().severity());
    }

    @Test
    void testScriptBlockedWhenFailOnScript() {
        String dsl = """
                {
                  "query": {
                    "script": {
                      "script": "doc['price'].value > 100"
                    }
                  }
                }
                """;
        EsDslException ex = assertThrows(EsDslException.class, () ->
                service.summarize("test-script-blocked", dsl, true, true));
        assertEquals(EsDslException.ErrorCode.SCRIPT_BLOCKED, ex.getErrorCode());
    }

    @Test
    void testWildcardWarningDetected() {
        String dsl = """
                {
                  "query": {
                    "wildcard": {
                      "title": "test*"
                    }
                  }
                }
                """;
        var result = service.summarize("test-wildcard", dsl, false, true);
        var wildcardWitness = result.riskWitnesses().stream()
                .filter(w -> "WILDCARD_QUERY".equals(w.type()))
                .findFirst();
        assertTrue(wildcardWitness.isPresent());
    }

    @Test
    void testRegexpWarningDetected() {
        String dsl = """
                {
                  "query": {
                    "regexp": {
                      "title": "test.*"
                    }
                  }
                }
                """;
        var result = service.summarize("test-regexp", dsl, false, true);
        var regexpWitness = result.riskWitnesses().stream()
                .filter(w -> "REGEXP_QUERY".equals(w.type()))
                .findFirst();
        assertTrue(regexpWitness.isPresent());
    }

    @Test
    void testDeepPaginationWarning() {
        String dsl = """
                {
                  "from": 9500,
                  "size": 1000,
                  "query": { "match_all": {} }
                }
                """;
        var result = service.summarize("test-deep-page", dsl, false, true);
        assertTrue(result.paginationInfo().isDeepPagination());
        var deepPageWitness = result.riskWitnesses().stream()
                .filter(w -> "DEEP_PAGINATION".equals(w.type()))
                .findFirst();
        assertTrue(deepPageWitness.isPresent());
    }

    @Test
    void testSearchAfterInfo() {
        String dsl = """
                {
                  "size": 10,
                  "query": { "match_all": {} },
                  "search_after": [1463538857, "tweet#654323"]
                }
                """;
        var result = service.summarize("test-search-after", dsl, false, true);
        assertTrue(result.paginationInfo().hasSearchAfter());
        var searchAfterDiag = result.diagnostics().stream()
                .filter(d -> "SEARCH_AFTER_USED".equals(d.code()))
                .findFirst();
        assertTrue(searchAfterDiag.isPresent());
    }

    @Test
    void testInvalidJsonThrowsException() {
        String dsl = "this is not json";
        EsDslException ex = assertThrows(EsDslException.class, () ->
                service.summarize("test-invalid", dsl, false, true));
        assertEquals(EsDslException.ErrorCode.INVALID_JSON, ex.getErrorCode());
    }

    @Test
    void testNestedBoolStructure() {
        String dsl = """
                {
                  "query": {
                    "bool": {
                      "must": [
                        {
                          "bool": {
                            "should": [
                              { "match": { "a": "1" } },
                              { "match": { "b": "2" } }
                            ]
                          }
                        },
                        { "term": { "c": "3" } }
                      ]
                    }
                  }
                }
                """;
        var result = service.summarize("test-nested-bool", dsl, false, true);
        assertTrue(result.boolClauseCounts().nestedBoolDepth() >= 2);
    }

    @Test
    void testEmptyDslThrowsException() {
        EsDslException ex = assertThrows(EsDslException.class, () ->
                service.summarize("test-empty", "", false, true));
        assertEquals(EsDslException.ErrorCode.INVALID_JSON, ex.getErrorCode());
    }

    @Test
    void testDeterministicSummary() {
        String dsl = """
                {
                  "query": {
                    "bool": {
                      "must": [
                        { "match": { "title": "test" } },
                        { "term": { "status": "active" } }
                      ]
                    }
                  },
                  "size": 10
                }
                """;
        var r1 = service.summarize("det", dsl, false, true);
        var r2 = service.summarize("det", dsl, false, true);
        assertEquals(r1.boolClauseCounts().mustCount(), r2.boolClauseCounts().mustCount());
        assertEquals(r1.totalNodes(), r2.totalNodes());
        assertEquals(r1.riskWitnesses().size(), r2.riskWitnesses().size());
    }
}
