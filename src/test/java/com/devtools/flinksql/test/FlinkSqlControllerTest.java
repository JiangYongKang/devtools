package com.devtools.flinksql.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.flinksql.FlinkSqlController;
import com.devtools.flinksql.FlinkSqlService;

/**
 * Flink SQL 窗口语义注释 HTTP 契约单测。
 * 覆盖：典型 TUMBLE 注释、缺 time attribute 分支、批量部分失败。
 * 不使用 @DisplayName；与任务 018/189 的端点路径不重合。
 */
@WebMvcTest(FlinkSqlController.class)
@Import(FlinkSqlService.class)
class FlinkSqlControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private static final String URL = "/api/flink-sql/window-annotate";
    private static final String BATCH_URL = "/api/flink-sql/window-annotate/batch";

    /** 中文说明：典型 TUMBLE 注释成功——含 WATERMARK 声明的完整场景。 */
    @Test
    void testAnnotateTumbleSuccess() throws Exception {
        String sql = "CREATE TABLE orders (\n"
                + "  order_id STRING,\n"
                + "  order_time TIMESTAMP(3),\n"
                + "  WATERMARK FOR order_time AS order_time - INTERVAL '5' SECOND\n"
                + ") WITH ('connector' = 'kafka');\n"
                + "SELECT TUMBLE_START(order_time, INTERVAL '1' HOUR), COUNT(*) "
                + "FROM orders GROUP BY TUMBLE(order_time, INTERVAL '1' HOUR)";
        String body = "{\"sqlId\":\"tumble-01\",\"sqlText\":" + escapeJson(sql) + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sqlId").value("tumble-01"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.windowCount").isNumber())
                .andExpect(jsonPath("$.windowAnnotations").isArray())
                .andExpect(jsonPath("$.windowAnnotations[0].windowFunction").value("TUMBLE"))
                .andExpect(jsonPath("$.flinkVersion").exists())
                .andExpect(jsonPath("$.windowRulesVersion").exists());
    }

    /** 中文说明：缺 time attribute 分支——触发 MISSING_TIME_ATTRIBUTE WARNING。 */
    @Test
    void testAnnotateMissingTimeAttributeBranch() throws Exception {
        String sql = "SELECT TUMBLE_START(col1, INTERVAL '1' HOUR), COUNT(*) "
                + "FROM t GROUP BY TUMBLE(col1, INTERVAL '1' HOUR)";
        String body = "{\"sqlId\":\"no-time-01\",\"sqlText\":" + escapeJson(sql) + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.diagnostics").isArray())
                .andExpect(jsonPath("$.diagnostics[?(@.code=='MISSING_TIME_ATTRIBUTE')]").exists())
                .andExpect(jsonPath("$.diagnostics[?(@.severity=='WARNING')]").exists());
    }

    /** 中文说明：空 SQL 文本——返回 400 INVALID_FORMAT。 */
    @Test
    void testAnnotateEmptySqlBadRequest() throws Exception {
        String body = "{\"sqlId\":\"empty-01\",\"sqlText\":\"\"}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_FORMAT"));
    }

    /** 中文说明：批量部分失败——返回 partialFailures 与对应 index。 */
    @Test
    void testAnnotateBatchPartialFailure() throws Exception {
        String goodSql = "SELECT TUMBLE_START(ts, INTERVAL '1' HOUR) FROM t GROUP BY TUMBLE(ts, INTERVAL '1' HOUR)";
        String body = "{\"items\":["
                + "{\"sqlId\":\"good\",\"sqlText\":" + escapeJson(goodSql) + "},"
                + "{\"sqlId\":\"bad\",\"sqlText\":\"\"}"
                + "]}";
        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results").isArray())
                .andExpect(jsonPath("$.results.length()").value(2))
                .andExpect(jsonPath("$.partialFailures").isArray())
                .andExpect(jsonPath("$.partialFailures.length()").value(1))
                .andExpect(jsonPath("$.partialFailures[0].index").value(1))
                .andExpect(jsonPath("$.partialFailures[0].errorCode").value("INVALID_FORMAT"));
    }

    /** 中文说明：批量空 items——返回空结果（不抛）。 */
    @Test
    void testAnnotateBatchEmpty() throws Exception {
        String body = "{\"items\":[]}";
        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results").isArray())
                .andExpect(jsonPath("$.results.length()").value(0));
    }

    /** 中文说明：JSON 字符串转义（最小实现，避免引入额外依赖）。 */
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
