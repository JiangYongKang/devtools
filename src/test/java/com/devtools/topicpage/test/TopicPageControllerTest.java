package com.devtools.topicpage.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.topicpage.TopicPageController;
import com.devtools.topicpage.TopicPageService;

/**
 * 专题页面编排 HTTP 契约单测。
 * 覆盖：典型合法编排、环依赖分支、缺失必选分支、组件未知、草稿截断、批量部分失败。
 * 不使用 @DisplayName；与其他任务端点路径不重合。
 */
@WebMvcTest(TopicPageController.class)
@Import(TopicPageService.class)
class TopicPageControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private static final String URL = "/api/topic-page/analyze";
    private static final String BATCH_URL = "/api/topic-page/analyze/batch";

    /** 中文说明：典型合法编排——含 PAGE_HEADER，验证 valid=true 与草稿版本。 */
    @Test
    void testAnalyzeSuccessValid() throws Exception {
        String body = "{\"topicId\":\"t1\",\"layoutText\":"
                + escapeJson(buildValidLayout())
                + ",\"failOnCycle\":false,\"idempotencyKey\":\"i1\",\"ruleVersion\":\"orchestration-rule-v1.0.0\"}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.topicId").value("t1"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.draftSaved").value(true))
                .andExpect(jsonPath("$.draftVersion").exists())
                .andExpect(jsonPath("$.componentCount").value(3))
                .andExpect(jsonPath("$.cycleWitnesses").isArray())
                .andExpect(jsonPath("$.cycleWitnesses.length()").value(0));
    }

    /** 中文说明：环依赖分支——A->B, B->A 触发 DEPENDENCY_CYCLE ERROR witness。 */
    @Test
    void testAnalyzeCycleBranch() throws Exception {
        String layout = "{"
                + "\"ruleVersion\":\"orchestration-rule-v1.0.0\","
                + "\"components\":["
                + "{\"id\":\"h\",\"type\":\"PAGE_HEADER\",\"parentId\":null},"
                + "{\"id\":\"a\",\"type\":\"TEXT_BLOCK\",\"parentId\":null},"
                + "{\"id\":\"b\",\"type\":\"IMAGE_BLOCK\",\"parentId\":null}"
                + "],"
                + "\"dependencies\":["
                + "{\"from\":\"a\",\"to\":\"b\"},"
                + "{\"from\":\"b\",\"to\":\"a\"}"
                + "]}";
        String body = "{\"topicId\":\"t-cycle\",\"layoutText\":"
                + escapeJson(layout)
                + ",\"failOnCycle\":false,\"idempotencyKey\":\"i-cycle\",\"ruleVersion\":\"orchestration-rule-v1.0.0\"}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.cycleWitnesses").isArray())
                .andExpect(jsonPath("$.cycleWitnesses.length()").value(1))
                .andExpect(jsonPath("$.cycleWitnesses[0].kind").value("DEPENDENCY_CYCLE"))
                .andExpect(jsonPath("$.cycleWitnesses[0].severity").value("ERROR"))
                .andExpect(jsonPath("$.cannotSaveReason").exists());
    }

    /** 中文说明：缺失必选 PAGE_HEADER 分支，返回 MISSING_REQUIRED。 */
    @Test
    void testAnalyzeMissingRequiredBranch() throws Exception {
        String layout = "{"
                + "\"ruleVersion\":\"orchestration-rule-v1.0.0\","
                + "\"components\":["
                + "{\"id\":\"text1\",\"type\":\"TEXT_BLOCK\",\"parentId\":null}"
                + "]}";
        String body = "{\"topicId\":\"t-miss\",\"layoutText\":"
                + escapeJson(layout)
                + ",\"failOnCycle\":false,\"idempotencyKey\":\"i-miss\",\"ruleVersion\":\"orchestration-rule-v1.0.0\"}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.missingRequired").isArray())
                .andExpect(jsonPath("$.missingRequired.length()").value(1))
                .andExpect(jsonPath("$.missingRequired[0].requiredType").value("PAGE_HEADER"))
                .andExpect(jsonPath("$.missingRequired[0].severity").value("ERROR"));
    }

    /** 中文说明：failOnCycle=true 且存在环，返回 400 CYCLE_BLOCKED。 */
    @Test
    void testAnalyzeCycleBlockedBranch() throws Exception {
        String layout = "{"
                + "\"ruleVersion\":\"orchestration-rule-v1.0.0\","
                + "\"components\":["
                + "{\"id\":\"h\",\"type\":\"PAGE_HEADER\",\"parentId\":null},"
                + "{\"id\":\"a\",\"type\":\"TEXT_BLOCK\",\"parentId\":null},"
                + "{\"id\":\"b\",\"type\":\"IMAGE_BLOCK\",\"parentId\":null}"
                + "],"
                + "\"dependencies\":["
                + "{\"from\":\"a\",\"to\":\"b\"},"
                + "{\"from\":\"b\",\"to\":\"a\"}"
                + "]}";
        String body = "{\"topicId\":\"t-block\",\"layoutText\":"
                + escapeJson(layout)
                + ",\"failOnCycle\":true,\"idempotencyKey\":\"i-block\",\"ruleVersion\":\"orchestration-rule-v1.0.0\"}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("CYCLE_BLOCKED"));
    }

    /** 中文说明：未知组件类型分支，返回 UNKNOWN_COMPONENT_TYPE 诊断。 */
    @Test
    void testAnalyzeUnknownComponentBranch() throws Exception {
        String layout = "{"
                + "\"ruleVersion\":\"orchestration-rule-v1.0.0\","
                + "\"components\":["
                + "{\"id\":\"h\",\"type\":\"PAGE_HEADER\",\"parentId\":null},"
                + "{\"id\":\"unk\",\"type\":\"MYSTERY_BOX\",\"parentId\":null}"
                + "]}";
        String body = "{\"topicId\":\"t-unk\",\"layoutText\":"
                + escapeJson(layout)
                + ",\"failOnCycle\":false,\"idempotencyKey\":\"i-unk\",\"ruleVersion\":\"orchestration-rule-v1.0.0\"}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.unknownComponents").isArray())
                .andExpect(jsonPath("$.unknownComponents.length()").value(1))
                .andExpect(jsonPath("$.unknownComponents[0].unknownType").value("MYSTERY_BOX"))
                .andExpect(jsonPath("$.unknownComponents[0].severity").value("ERROR"));
    }

    /** 中文说明：非法 JSON 分支返回 400 INVALID_FORMAT。 */
    @Test
    void testAnalyzeInvalidFormatBranch() throws Exception {
        String body = "{\"topicId\":\"t-bad\",\"layoutText\":\"not-a-json-object\",\"failOnCycle\":false,\"ruleVersion\":\"orchestration-rule-v1.0.0\"}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_FORMAT"));
    }

    /** 中文说明：批量部分失败——返回 partialFailures 与对应 index。 */
    @Test
    void testAnalyzeBatchPartialFailure() throws Exception {
        String body = "{\"items\":["
                + "{\"topicId\":\"ok\",\"layoutText\":"
                + escapeJson(buildValidLayout())
                + ",\"failOnCycle\":false,\"idempotencyKey\":\"ok-i\",\"ruleVersion\":\"orchestration-rule-v1.0.0\"},"
                + "{\"topicId\":\"bad\",\"layoutText\":\"garbage\",\"failOnCycle\":false,\"idempotencyKey\":\"bad-i\",\"ruleVersion\":\"orchestration-rule-v1.0.0\"}"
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

    private String buildValidLayout() {
        return "{"
                + "\"ruleVersion\":\"orchestration-rule-v1.0.0\","
                + "\"components\":["
                + "{\"id\":\"h\",\"type\":\"PAGE_HEADER\",\"parentId\":null},"
                + "{\"id\":\"sec\",\"type\":\"SECTION_CONTAINER\",\"parentId\":null},"
                + "{\"id\":\"t1\",\"type\":\"TEXT_BLOCK\",\"parentId\":\"sec\"}"
                + "]}";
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
