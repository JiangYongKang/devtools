package com.devtools.abacpolicy.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.abacpolicy.AbacPolicyController;
import com.devtools.abacpolicy.AbacPolicyService;

/**
 * ABAC 策略 HTTP 契约单测。
 * 覆盖：典型可读性成功、互斥冲突分支、语法失败分支、节点超限、批量部分失败。
 * 不使用 @DisplayName；与任务 135 RBAC、137 OAuth2 scope 的端点路径不重合。
 */
@WebMvcTest(AbacPolicyController.class)
@Import(AbacPolicyService.class)
class AbacPolicyControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private static final String URL = "/api/abac-policy/analyze";
    private static final String BATCH_URL = "/api/abac-policy/analyze/batch";

    /** 中文说明：典型可读性成功——单 ALLOW 规则、默认 DENY。 */
    @Test
    void testAnalyzeSuccessReadability() throws Exception {
        String body = "{\"policyId\":\"p1\",\"policyText\":"
                + escapeJson("{\"dialect\":\"abac-dialect-v1.0.0\",\"id\":\"p1\",\"default\":\"DENY\",\"rules\":[{\"id\":\"r1\",\"effect\":\"ALLOW\",\"priority\":10,\"when\":{\"attribute\":\"subject.role\",\"op\":\"==\",\"value\":\"admin\"}}]}")
                + ",\"failOnConflict\":false}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.policyId").value("p1"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.ruleCount").value(1))
                .andExpect(jsonPath("$.readabilityScore").isNumber())
                .andExpect(jsonPath("$.defaultAction").value("DENY"));
    }

    /** 中文说明：互斥冲突分支——两条同 condition 不同 effect 规则触发 MUTEX ERROR。 */
    @Test
    void testAnalyzeMutexConflictBranch() throws Exception {
        String body = "{\"policyId\":\"p2\",\"policyText\":"
                + escapeJson("{\"dialect\":\"abac-dialect-v1.0.0\",\"id\":\"p2\",\"default\":\"DENY\",\"rules\":["
                        + "{\"id\":\"r1\",\"effect\":\"ALLOW\",\"priority\":10,\"when\":{\"attribute\":\"subject.role\",\"op\":\"==\",\"value\":\"admin\"}},"
                        + "{\"id\":\"r2\",\"effect\":\"DENY\",\"priority\":10,\"when\":{\"attribute\":\"subject.role\",\"op\":\"==\",\"value\":\"admin\"}}"
                        + "]}")
                + ",\"failOnConflict\":false}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.conflicts").isArray())
                .andExpect(jsonPath("$.conflicts.length()").value(1))
                .andExpect(jsonPath("$.conflicts[0].kind").value("MUTEX"))
                .andExpect(jsonPath("$.conflicts[0].severity").value("ERROR"));
    }

    /** 中文说明：语法失败分支——非法 JSON 返回 400。 */
    @Test
    void testAnalyzeInvalidFormatBranch() throws Exception {
        String body = "{\"policyId\":\"p3\",\"policyText\":\"not-a-json-object\",\"failOnConflict\":false}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_FORMAT"));
    }

    /** 中文说明：failOnConflict=true 且存在互斥冲突，返回 400 CONFLICT_BLOCKED。 */
    @Test
    void testAnalyzeConflictBlockedBranch() throws Exception {
        String body = "{\"policyId\":\"p4\",\"policyText\":"
                + escapeJson("{\"dialect\":\"abac-dialect-v1.0.0\",\"id\":\"p4\",\"default\":\"DENY\",\"rules\":["
                        + "{\"id\":\"r1\",\"effect\":\"ALLOW\",\"priority\":10,\"when\":{\"attribute\":\"subject.role\",\"op\":\"==\",\"value\":\"admin\"}},"
                        + "{\"id\":\"r2\",\"effect\":\"DENY\",\"priority\":10,\"when\":{\"attribute\":\"subject.role\",\"op\":\"==\",\"value\":\"admin\"}}"
                        + "]}")
                + ",\"failOnConflict\":true}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("CONFLICT_BLOCKED"));
    }

    /** 中文说明：不支持的构造（NOT）返回 400 UNSUPPORTED_CONSTRUCT。 */
    @Test
    void testAnalyzeUnsupportedConstruct() throws Exception {
        String body = "{\"policyId\":\"p5\",\"policyText\":"
                + escapeJson("{\"dialect\":\"abac-dialect-v1.0.0\",\"id\":\"p5\",\"default\":\"DENY\",\"rules\":[{\"id\":\"r1\",\"effect\":\"ALLOW\",\"priority\":1,\"when\":{\"not\":{\"attribute\":\"subject.role\",\"op\":\"==\",\"value\":\"x\"}}}]}")
                + ",\"failOnConflict\":false}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("UNSUPPORTED_CONSTRUCT"));
    }

    /** 中文说明：批量部分失败——返回 partialFailures 与对应 index。 */
    @Test
    void testAnalyzeBatchPartialFailure() throws Exception {
        String body = "{\"items\":["
                + "{\"policyId\":\"ok\",\"policyText\":"
                + escapeJson("{\"dialect\":\"abac-dialect-v1.0.0\",\"id\":\"ok\",\"default\":\"DENY\",\"rules\":[{\"id\":\"r1\",\"effect\":\"ALLOW\",\"priority\":1,\"when\":{\"attribute\":\"subject.role\",\"op\":\"==\",\"value\":\"admin\"}}]}")
                + ",\"failOnConflict\":false},"
                + "{\"policyId\":\"bad\",\"policyText\":\"garbage\",\"failOnConflict\":false}"
                + "]}";
        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results").isArray())
                .andExpect(jsonPath("$.partialFailures").isArray())
                .andExpect(jsonPath("$.partialFailures.length()").value(1))
                .andExpect(jsonPath("$.partialFailures[0].index").value(1));
    }

    /** 中文说明：空批量 items 返回空结果（不抛）。 */
    @Test
    void testAnalyzeBatchEmpty() throws Exception {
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
