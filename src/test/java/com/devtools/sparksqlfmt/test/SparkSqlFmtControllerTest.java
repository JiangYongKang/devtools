package com.devtools.sparksqlfmt.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.sparksqlfmt.SparkSqlFmtController;
import com.devtools.sparksqlfmt.SparkSqlFmtService;

@WebMvcTest(SparkSqlFmtController.class)
@Import(SparkSqlFmtService.class)
class SparkSqlFmtControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testFormatEndpoint_CteSelect() throws Exception {
        String requestBody = """
            {
                "sql": "WITH sales AS (SELECT id, amount FROM orders WHERE status = 'complete') SELECT * FROM sales",
                "keywordCase": "UPPER",
                "indentWidth": 4,
                "commentPolicy": "KEEP",
                "uppercasedInBackticks": false
            }
            """;

        mockMvc.perform(post("/api/spark-sql-fmt/format")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.formattedSql").exists())
                .andExpect(jsonPath("$.dialectVersion").value("spark-sql-dialect-v1.0.0"))
                .andExpect(jsonPath("$.cteChain").isArray())
                .andExpect(jsonPath("$.cteChain[0].name").value("sales"));
    }

    @Test
    void testFormatEndpoint_UnterminatedString() throws Exception {
        String requestBody = """
            {
                "sql": "SELECT * FROM users WHERE name = 'unterminated",
                "keywordCase": "UPPER"
            }
            """;

        mockMvc.perform(post("/api/spark-sql-fmt/format")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("UNTERMINATED_STRING"))
                .andExpect(jsonPath("$.errorMessage").exists());
    }

    @Test
    void testFormatEndpoint_EmptyInput() throws Exception {
        String requestBody = """
            {
                "sql": "   "
            }
            """;

        mockMvc.perform(post("/api/spark-sql-fmt/format")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("EMPTY_INPUT"));
    }

    @Test
    void testBatchEndpoint_PartialFailures() throws Exception {
        String requestBody = """
            {
                "items": [
                    {
                        "sql": "SELECT 1",
                        "keywordCase": "UPPER"
                    },
                    {
                        "sql": null
                    },
                    {
                        "sql": "SELECT name FROM users",
                        "keywordCase": "UPPER"
                    }
                ]
            }
            """;

        mockMvc.perform(post("/api/spark-sql-fmt/format/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results").isArray())
                .andExpect(jsonPath("$.results[0]").exists())
                .andExpect(jsonPath("$.results[1]").doesNotExist())
                .andExpect(jsonPath("$.results[2]").exists())
                .andExpect(jsonPath("$.partialFailures").isArray())
                .andExpect(jsonPath("$.partialFailures[0].index").value(1))
                .andExpect(jsonPath("$.partialFailures[0].errorCode").value("NULL_INPUT"));
    }

    @Test
    void testFormatEndpoint_SparkExtensionWarning() throws Exception {
        String requestBody = """
            {
                "sql": "SELECT t.id FROM table1 LATERAL VIEW explode(array_col) t AS id"
            }
            """;

        mockMvc.perform(post("/api/spark-sql-fmt/format")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unsupportedClauses").isArray())
                .andExpect(jsonPath("$.unsupportedClauses[0].clauseType").value("LATERAL_VIEW"));
    }

    @Test
    void testFormatEndpoint_DefaultOptions() throws Exception {
        String requestBody = """
            {
                "sql": "select id from users"
            }
            """;

        mockMvc.perform(post("/api/spark-sql-fmt/format")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.formattedSql").value("SELECT\n    id\nFROM\n    users"));
    }
}
