package com.devtools.sqlexplain.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.sqlexplain.SqlExplainController;
import com.devtools.sqlexplain.SqlExplainService;

/**
 * SQL 执行计划 HTTP 契约单测。
 * 覆盖：典型 Postgres/MySQL 风格计划、未知格式、截断分支、批量部分失败。
 * 不使用 @DisplayName。
 * 与任务 018/181 的端点路径不重合。
 */
@WebMvcTest(SqlExplainController.class)
@Import(SqlExplainService.class)
class SqlExplainControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private static final String URL = "/api/sqlexplain/analyze";
    private static final String BATCH_URL = "/api/sqlexplain/analyze/batch";

    @Test
    void testPostgresAnalyzeSuccess() throws Exception {
        String planText = """
                Nested Loop  (cost=0.00..500.00 rows=1000 width=64) (actual time=0.010..10.500 rows=950 loops=1)
                  ->  Index Scan using idx_users_id on users  (cost=0.00..50.00 rows=100 width=32) (actual time=0.005..0.500 rows=100 loops=1)
                  ->  Seq Scan on orders  (cost=0.00..4.50 rows=10 width=32) (actual time=0.010..0.100 rows=10 loops=100)
                """;
        String body = String.format(
                "{\"planId\":\"p1\",\"planText\":%s,\"dialect\":\"POSTGRES\",\"topN\":5,\"deviationThreshold\":10.0,\"includeNodeDetails\":true}",
                escapeJson(planText));

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planId").value("p1"))
                .andExpect(jsonPath("$.detectedDialect").value("POSTGRES"))
                .andExpect(jsonPath("$.totalNodes").value(3))
                .andExpect(jsonPath("$.isAnalyzed").value(true))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.seqScanWarnings").isArray())
                .andExpect(jsonPath("$.seqScanWarnings.length()").value(1))
                .andExpect(jsonPath("$.maxCostWitness.nodeType").value("Nested Loop"))
                .andExpect(jsonPath("$.maxTimeWitness.nodeType").value("Nested Loop"))
                .andExpect(jsonPath("$.nodeDetails").isArray())
                .andExpect(jsonPath("$.nodeDetails.length()").value(3));
    }

    @Test
    void testPostgresTextWithoutAnalyze() throws Exception {
        String planText = """
                Hash Join  (cost=100.00..500.00 rows=1000 width=64)
                  ->  Seq Scan on users  (cost=0.00..100.00 rows=10000 width=32)
                  ->  Hash  (cost=50.00..50.00 rows=1000 width=32)
                """;
        String body = String.format(
                "{\"planId\":\"p2\",\"planText\":%s,\"topN\":3}",
                escapeJson(planText));

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planId").value("p2"))
                .andExpect(jsonPath("$.isAnalyzed").value(false))
                .andExpect(jsonPath("$.maxTimeWitness").isEmpty())
                .andExpect(jsonPath("$.seqScanWarnings.length()").value(1))
                .andExpect(jsonPath("$.topSlowNodes.length()").value(3));
    }

    @Test
    void testMysqlTreeFormat() throws Exception {
        String planText = """
                |->   NESTED LOOP
                |   |->   TABLE SCAN `users`  (cost=100.00 rows=1000)
                |   |->   INDEX SCAN `orders` USING `idx_user_id`  (cost=1.00 rows=1)
                """;
        String body = String.format(
                "{\"planId\":\"p3\",\"planText\":%s,\"dialect\":\"MYSQL\"}",
                escapeJson(planText));

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planId").value("p3"))
                .andExpect(jsonPath("$.detectedDialect").value("MYSQL"))
                .andExpect(jsonPath("$.totalNodes").value(3))
                .andExpect(jsonPath("$.seqScanWarnings.length()").value(1));
    }

    @Test
    void testUnknownFormatReturns400() throws Exception {
        String body = "{\"planId\":\"p4\",\"planText\":\"this is not a valid plan\"}";

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("FORMAT_UNKNOWN"));
    }

    @Test
    void testEmptyInputReturns400() throws Exception {
        String body = "{\"planId\":\"p5\",\"planText\":\"\"}";

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("EMPTY_INPUT"));
    }

    @Test
    void testBatchPartialFailure() throws Exception {
        String goodPlan = """
                Seq Scan on users  (cost=0.00..100.00 rows=1000 width=32)
                """;
        String body = String.format(
                "{\"items\":["
                        + "{\"planId\":\"ok\",\"planText\":%s},"
                        + "{\"planId\":\"bad\",\"planText\":\"garbage\"}"
                        + "]}",
                escapeJson(goodPlan));

        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results").isArray())
                .andExpect(jsonPath("$.results.length()").value(2))
                .andExpect(jsonPath("$.results[0].planId").value("ok"))
                .andExpect(jsonPath("$.results[1]").isEmpty())
                .andExpect(jsonPath("$.partialFailures").isArray())
                .andExpect(jsonPath("$.partialFailures.length()").value(1))
                .andExpect(jsonPath("$.partialFailures[0].index").value(1))
                .andExpect(jsonPath("$.partialFailures[0].errorCode").value("FORMAT_UNKNOWN"));
    }

    @Test
    void testHighlightsInResponse() throws Exception {
        String planText = """
                Nested Loop  (cost=0.00..1000.00 rows=10 width=64)
                  ->  Seq Scan on users  (cost=0.00..50.00 rows=100 width=32)
                  ->  Seq Scan on orders  (cost=0.00..5.00 rows=1 width=32)
                """;
        String body = String.format(
                "{\"planId\":\"p6\",\"planText\":%s}",
                escapeJson(planText));

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.highlights").isArray())
                .andExpect(jsonPath("$.highlights.length()").value(4))
                .andExpect(jsonPath("$.highlights[0]").value("Total nodes: 3"));
    }

    @Test
    void testEmptyBatchReturnsEmptyResults() throws Exception {
        String body = "{\"items\":[]}";

        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results").isArray())
                .andExpect(jsonPath("$.results.length()").value(0))
                .andExpect(jsonPath("$.partialFailures").isArray())
                .andExpect(jsonPath("$.partialFailures.length()").value(0));
    }

    private String escapeJson(String s) {
        StringBuilder out = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> out.append(c);
            }
        }
        out.append("\"");
        return out.toString();
    }
}
