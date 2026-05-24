package com.devtools.rediscmd.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.rediscmd.RedisCmdController;
import com.devtools.rediscmd.RedisCmdService;

/**
 * Redis 命令 HTTP 契约单测。
 * 覆盖：典型 GET/SET 注释、FLUSH 警告、parse 失败、体量拒绝、批量部分失败。
 * 不使用 @DisplayName；API 契约在 DOC_184.md 中锁定。
 */
@WebMvcTest(RedisCmdController.class)
@Import(RedisCmdService.class)
class RedisCmdControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private static final String URL = "/api/redis-cmd/annotate";
    private static final String BATCH_URL = "/api/redis-cmd/annotate/batch";

    @Test
    void testAnnotateGetSetSuccess() throws Exception {
        String body = "{\"requestId\":\"test1\",\"commandText\":\"GET user:1\\nSET product:1 value1 EX 60\",\"failOnHighRisk\":false}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestId").value("test1"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.annotatedCount").value(2))
                .andExpect(jsonPath("$.annotations[0].commandName").value("GET"))
                .andExpect(jsonPath("$.annotations[1].commandName").value("SET"))
                .andExpect(jsonPath("$.annotations[1].ttlHint").value("60s"));
    }

    @Test
    void testAnnotateFlushWarning() throws Exception {
        String body = "{\"requestId\":\"test2\",\"commandText\":\"FLUSHALL\",\"failOnHighRisk\":false}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.highRiskCount").value(1))
                .andExpect(jsonPath("$.highRiskWitnesses[0].commandName").value("FLUSHALL"))
                .andExpect(jsonPath("$.highRiskWitnesses[0].riskLevel").value("CRITICAL"));
    }

    @Test
    void testAnnotateParseFailure() throws Exception {
        String body = "{\"requestId\":\"test3\",\"commandText\":\"SET key \\\"unclosed value\",\"failOnHighRisk\":false}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.parseFailureCount").value(1))
                .andExpect(jsonPath("$.parseFailures[0].lineNumber").value(1))
                .andExpect(jsonPath("$.parseFailures[0].errorMessage").value("unclosed quote"));
    }

    @Test
    void testAnnotateHighRiskBlocked() throws Exception {
        String body = "{\"requestId\":\"test4\",\"commandText\":\"FLUSHDB\",\"failOnHighRisk\":true,\"blockHighRiskLevels\":[\"CRITICAL\"]}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("HIGH_RISK_BLOCKED"));
    }

    @Test
    void testAnnotateAuthMasked() throws Exception {
        String body = "{\"requestId\":\"test5\",\"commandText\":\"AUTH mysecretpassword\",\"failOnHighRisk\":false}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.annotations[0].commandName").value("AUTH"))
                .andExpect(jsonPath("$.annotations[0].annotation").value("认证请求（口令已掩码）"));
    }

    @Test
    void testAnnotateKeysHighRisk() throws Exception {
        String body = "{\"requestId\":\"test6\",\"commandText\":\"KEYS *\",\"failOnHighRisk\":false}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.highRiskCount").value(1))
                .andExpect(jsonPath("$.highRiskWitnesses[0].riskLevel").value("HIGH"));
    }

    @Test
    void testBatchPartialFailure() throws Exception {
        String body = "{\"items\":["
                + "{\"requestId\":\"ok\",\"commandText\":\"PING\",\"failOnHighRisk\":false},"
                + "{\"requestId\":\"bad\",\"commandText\":\"SET k \\\"unclosed\",\"failOnHighRisk\":false}"
                + "]}";
        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results").isArray())
                .andExpect(jsonPath("$.partialFailures").isArray())
                .andExpect(jsonPath("$.partialFailures.length()").value(0));
    }

    @Test
    void testBatchWithNullItem() throws Exception {
        String body = "{\"items\":["
                + "{\"requestId\":\"ok\",\"commandText\":\"GET k1\",\"failOnHighRisk\":false},"
                + "null"
                + "]}";
        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results.length()").value(2))
                .andExpect(jsonPath("$.partialFailures.length()").value(1))
                .andExpect(jsonPath("$.partialFailures[0].index").value(1));
    }

    @Test
    void testAnnotateMultiExecBlock() throws Exception {
        String body = "{\"requestId\":\"test7\",\"commandText\":\"MULTI\\nSET k1 v1\\nGET k2\\nEXEC\",\"failOnHighRisk\":false}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.annotatedCount").value(4))
                .andExpect(jsonPath("$.annotations[0].commandName").value("MULTI"))
                .andExpect(jsonPath("$.annotations[1].inMultiBlock").value(true))
                .andExpect(jsonPath("$.annotations[3].commandName").value("EXEC"));
    }

    @Test
    void testAnnotateDbHint() throws Exception {
        String body = "{\"requestId\":\"test8\",\"commandText\":\"SELECT 3\",\"failOnHighRisk\":false}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.annotations[0].dbHint").value("3"));
    }

    @Test
    void testInvalidFormatNullRequest() throws Exception {
        String body = "null";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_FORMAT"));
    }

    @Test
    void testCommandTableVersion() throws Exception {
        String body = "{\"requestId\":\"test9\",\"commandText\":\"PING\",\"failOnHighRisk\":false}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.commandTableVersion").value("redis-cmd-table-v1.0.0"));
    }
}
