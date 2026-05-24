package com.devtools.esdsl.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.esdsl.EsDslController;
import com.devtools.esdsl.EsDslService;

@WebMvcTest(EsDslController.class)
@Import(EsDslService.class)
class EsDslControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testSummarizeSuccess() throws Exception {
        String requestBody = """
                {
                  "dslId": "test-001",
                  "dsl": {
                    "query": {
                      "bool": {
                        "must": [
                          { "match": { "title": "elasticsearch" } },
                          { "term": { "status": "published" } }
                        ]
                      }
                    },
                    "size": 10
                  }
                }
                """;
        mockMvc.perform(post("/api/es-dsl/summarize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.dslId").value("test-001"))
                .andExpect(jsonPath("$.topLevelStructure.hasQuery").value(true))
                .andExpect(jsonPath("$.boolClauseCounts.mustCount").value(2));
    }

    @Test
    void testSummarizeWithScriptWarning() throws Exception {
        String requestBody = """
                {
                  "dslId": "test-script",
                  "dsl": {
                    "query": {
                      "script": {
                        "script": "doc['price'].value > 100"
                      }
                    }
                  }
                }
                """;
        mockMvc.perform(post("/api/es-dsl/summarize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.riskWitnesses[0].type").value("SCRIPT_QUERY"))
                .andExpect(jsonPath("$.riskWitnesses[0].severity").value("WARNING"));
    }

    @Test
    void testSummarizeWithScriptBlocked() throws Exception {
        String requestBody = """
                {
                  "dslId": "test-blocked",
                  "failOnScript": true,
                  "dsl": {
                    "query": {
                      "script": {
                        "script": "doc['price'].value > 100"
                      }
                    }
                  }
                }
                """;
        mockMvc.perform(post("/api/es-dsl/summarize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("SCRIPT_BLOCKED"));
    }

    @Test
    void testSummarizeInvalidJson() throws Exception {
        String requestBody = """
                {
                  "dslId": "test-invalid",
                  "dsl": "this is not valid json object"
                }
                """;
        mockMvc.perform(post("/api/es-dsl/summarize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_JSON"));
    }

    @Test
    void testSummarizeWithDeepPagination() throws Exception {
        String requestBody = """
                {
                  "dslId": "test-deep",
                  "dsl": {
                    "from": 9500,
                    "size": 1000,
                    "query": { "match_all": {} }
                  }
                }
                """;
        mockMvc.perform(post("/api/es-dsl/summarize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paginationInfo.isDeepPagination").value(true))
                .andExpect(jsonPath("$.riskWitnesses[0].type").value("DEEP_PAGINATION"));
    }

    @Test
    void testBatchWithPartialFailure() throws Exception {
        String requestBody = """
                {
                  "items": [
                    {
                      "dslId": "ok-1",
                      "dsl": {"query": {"match_all": {}}}
                    },
                    {
                      "dslId": "bad",
                      "dsl": "invalid json"
                    },
                    {
                      "dslId": "ok-2",
                      "dsl": {"query": {"term": {"status": "active"}}}
                    }
                  ]
                }
                """;
        mockMvc.perform(post("/api/es-dsl/summarize/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results.length()").value(3))
                .andExpect(jsonPath("$.results[0].success").value(true))
                .andExpect(jsonPath("$.results[1]").isEmpty())
                .andExpect(jsonPath("$.results[2].success").value(true))
                .andExpect(jsonPath("$.partialFailures.length()").value(1))
                .andExpect(jsonPath("$.partialFailures[0].index").value(1))
                .andExpect(jsonPath("$.partialFailures[0].errorCode").value("INVALID_JSON"));
    }

    @Test
    void testSummarizeWithAggs() throws Exception {
        String requestBody = """
                {
                  "dslId": "test-aggs",
                  "dsl": {
                    "query": { "match_all": {} },
                    "aggs": {
                      "by_cat": { "terms": { "field": "category" } },
                      "avg_price": { "avg": { "field": "price" } }
                    }
                  }
                }
                """;
        mockMvc.perform(post("/api/es-dsl/summarize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.topLevelStructure.hasAggs").value(true))
                .andExpect(jsonPath("$.aggSummary.totalAggs").value(2))
                .andExpect(jsonPath("$.aggSummary.aggTypes").isArray());
    }

    @Test
    void testResponseStructureValidation() throws Exception {
        String requestBody = """
                {
                  "dslId": "struct-test",
                  "dsl": {"query": {"match": {"title": "test"}}}
                }
                """;
        mockMvc.perform(post("/api/es-dsl/summarize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dslSubsetVersion").exists())
                .andExpect(jsonPath("$.summaryRulesVersion").exists())
                .andExpect(jsonPath("$.topLevelStructure").exists())
                .andExpect(jsonPath("$.boolClauseCounts").exists())
                .andExpect(jsonPath("$.aggSummary").exists())
                .andExpect(jsonPath("$.paginationInfo").exists())
                .andExpect(jsonPath("$.riskWitnesses").isArray())
                .andExpect(jsonPath("$.diagnostics").isArray())
                .andExpect(jsonPath("$.totalNodes").isNumber())
                .andExpect(jsonPath("$.maxDepth").isNumber())
                .andExpect(jsonPath("$.dslBytes").isNumber())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void testSummarizeWithWildcard() throws Exception {
        String requestBody = """
                {
                  "dslId": "test-wc",
                  "dsl": {"query": {"wildcard": {"title": "test*"}}}
                }
                """;
        mockMvc.perform(post("/api/es-dsl/summarize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.riskWitnesses[0].type").value("WILDCARD_QUERY"))
                .andExpect(jsonPath("$.riskWitnesses[0].severity").value("WARNING"));
    }

    @Test
    void testSummarizeWithRegexp() throws Exception {
        String requestBody = """
                {
                  "dslId": "test-re",
                  "dsl": {"query": {"regexp": {"title": "test.+"}}}
                }
                """;
        mockMvc.perform(post("/api/es-dsl/summarize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.riskWitnesses[0].type").value("REGEXP_QUERY"))
                .andExpect(jsonPath("$.riskWitnesses[0].severity").value("WARNING"));
    }
}
