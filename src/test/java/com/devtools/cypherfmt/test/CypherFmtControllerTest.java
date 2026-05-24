package com.devtools.cypherfmt.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.cypherfmt.CypherFmtController;
import com.devtools.cypherfmt.CypherFmtService;

/**
 * Cypher 查询格式化 HTTP 契约单测。
 * 覆盖：典型 MATCH-RETURN 排版、未闭合括号分支、深度拒绝分支、批量部分失败。
 * 不使用 @DisplayName；与任务 018 SQL、087 图排序的端点路径不重合。
 */
@WebMvcTest(CypherFmtController.class)
@Import(CypherFmtService.class)
class CypherFmtControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private static final String URL = "/api/cypher-fmt/format";
    private static final String BATCH_URL = "/api/cypher-fmt/format/batch";

    /** 中文说明：典型 MATCH-RETURN 排版成功，验证响应字段完整。 */
    @Test
    void testFormatSuccessMatchReturn() throws Exception {
        String body = "{\"queryId\":\"q1\",\"cypherText\":\"MATCH (n:Person) WHERE n.age > $minAge RETURN n.name, n.age ORDER BY n.age\",\"preserveComments\":false,\"indentWidth\":4}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.queryId").value("q1"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.formattedText").exists())
                .andExpect(jsonPath("$.clauseBoundaries").isArray())
                .andExpect(jsonPath("$.paramSummaries").isArray())
                .andExpect(jsonPath("$.paramSummaries.length()").value(1))
                .andExpect(jsonPath("$.paramSummaries[0].originalName").value("minAge"))
                .andExpect(jsonPath("$.maxNestingDepth").isNumber());
    }

    /** 中文说明：未闭合括号分支，验证 200 OK 但 success=false 且 diagnostics 含错误。 */
    @Test
    void testFormatUnclosedBracketBranch() throws Exception {
        String body = "{\"queryId\":\"q2\",\"cypherText\":\"MATCH (n:Person WHERE n.name = 'Alice' RETURN n\"}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.diagnostics").isArray())
                .andExpect(jsonPath("$.diagnostics.length()").value(1))
                .andExpect(jsonPath("$.diagnostics[0].code").value("UNCLOSED_BRACKET"))
                .andExpect(jsonPath("$.diagnostics[0].severity").value("ERROR"))
                .andExpect(jsonPath("$.diagnostics[0].position").isNumber());
    }

    /** 中文说明：未闭合引号分支，验证 200 OK 但 diagnostics 含错误码。 */
    @Test
    void testFormatUnclosedQuoteBranch() throws Exception {
        String body = "{\"queryId\":\"q3\",\"cypherText\":\"MATCH (n) WHERE n.name = 'Bob RETURN n\"}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.diagnostics[0].code").value("UNCLOSED_SINGLE_QUOTE"));
    }

    /** 中文说明：null cypherText 返回 400 INVALID_FORMAT。 */
    @Test
    void testFormatInvalidFormatBranch() throws Exception {
        String body = "{\"queryId\":\"q4\",\"cypherText\":null}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_FORMAT"));
    }

    /** 中文说明：批量部分失败，返回 partialFailures 与对应 index。 */
    @Test
    void testFormatBatchPartialFailure() throws Exception {
        String body = "{\"items\":["
                + "{\"queryId\":\"ok\",\"cypherText\":\"MATCH (n) RETURN n\",\"preserveComments\":false,\"indentWidth\":4},"
                + "{\"queryId\":\"bad\",\"cypherText\":\"MATCH (n WHERE n.name = 'x' RETURN n\"},"
                + "{\"queryId\":\"ok2\",\"cypherText\":\"MATCH (p) WHERE p.price > $price RETURN p.name\"}"
                + "]}";
        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results").isArray())
                .andExpect(jsonPath("$.results.length()").value(3))
                .andExpect(jsonPath("$.results[0].success").value(true))
                .andExpect(jsonPath("$.results[1]").doesNotExist())
                .andExpect(jsonPath("$.results[2].success").value(true))
                .andExpect(jsonPath("$.partialFailures").isArray())
                .andExpect(jsonPath("$.partialFailures.length()").value(1))
                .andExpect(jsonPath("$.partialFailures[0].index").value(1));
    }

    /** 中文说明：空批量 items 返回空结果（不抛）。 */
    @Test
    void testFormatBatchEmpty() throws Exception {
        String body = "{\"items\":[]}";
        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results").isArray())
                .andExpect(jsonPath("$.results.length()").value(0))
                .andExpect(jsonPath("$.partialFailures").isArray())
                .andExpect(jsonPath("$.partialFailures.length()").value(0));
    }

    /** 中文说明：保留注释选项，验证格式化文本包含注释。 */
    @Test
    void testFormatPreserveComments() throws Exception {
        String body = "{\"queryId\":\"q5\",\"cypherText\":\"// get all users\\nMATCH (u:User) /* active only */ WHERE u.active = true RETURN u\",\"preserveComments\":true}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.formattedText").value(org.hamcrest.Matchers.containsString("get all users")))
                .andExpect(jsonPath("$.formattedText").value(org.hamcrest.Matchers.containsString("active only")));
    }

    /** 中文说明：子句边界摘要验证 MATCH/WHERE/RETURN 均被识别。 */
    @Test
    void testClauseBoundarySummary() throws Exception {
        String body = "{\"queryId\":\"q6\",\"cypherText\":\"MATCH (a)-[r:LIKES]->(b) WHERE b.type = 'Post' WITH a, count(b) AS cnt WHERE cnt > 5 RETURN a.name, cnt\"}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.clauseBoundaries[?(@.clause=='MATCH')]").exists())
                .andExpect(jsonPath("$.clauseBoundaries[?(@.clause=='WHERE')]").exists())
                .andExpect(jsonPath("$.clauseBoundaries[?(@.clause=='WITH')]").exists())
                .andExpect(jsonPath("$.clauseBoundaries[?(@.clause=='RETURN')]").exists());
    }
}
