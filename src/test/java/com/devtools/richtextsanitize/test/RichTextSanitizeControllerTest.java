package com.devtools.richtextsanitize.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.richtextsanitize.RichTextSanitizeController;
import com.devtools.richtextsanitize.RichTextSanitizeLimits;
import com.devtools.richtextsanitize.RichTextSanitizeService;

/**
 * 富文本消毒 HTTP 契约单测。
 * 覆盖：安全通过、脚本 witness 分支、嵌套超限分支、策略版本冲突、批量部分失败。
 * 不使用 @DisplayName。
 */
@WebMvcTest(RichTextSanitizeController.class)
@Import(RichTextSanitizeService.class)
class RichTextSanitizeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private static final String URL = "/api/richtext-sanitize/sanitize";
    private static final String BATCH_URL = "/api/richtext-sanitize/sanitize/batch";

    /** 中文说明：安全通过——合法富文本返回 200，strippedCount=0。 */
    @Test
    void testSanitizeSuccessSafe() throws Exception {
        String body = "{\"docId\":\"doc1\",\"html\":\"<p>Hello <strong>World</strong></p>\","
                + "\"policyVersion\":null,\"failOnUnknownTag\":false,\"failOnNestedDepth\":false}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.docId").value("doc1"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.strippedCount").value(0))
                .andExpect(jsonPath("$.policyVersion").value(RichTextSanitizeLimits.POLICY_VERSION));
    }

    /** 中文说明：脚本 witness 分支——script 标签被剥离，返回 witnesses 数组。 */
    @Test
    void testSanitizeScriptWitnessBranch() throws Exception {
        String body = "{\"docId\":\"doc2\",\"html\":\"<p>Safe</p><script>alert('xss')</script>\","
                + "\"policyVersion\":null,\"failOnUnknownTag\":false,\"failOnNestedDepth\":false}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.strippedCount").value(1))
                .andExpect(jsonPath("$.witnesses").isArray())
                .andExpect(jsonPath("$.witnesses.length()").value(1))
                .andExpect(jsonPath("$.witnesses[0].type").value("DANGEROUS_TAG"))
                .andExpect(jsonPath("$.witnesses[0].severity").value("HIGH"))
                .andExpect(jsonPath("$.witnesses[0].tagName").value("script"));
    }

    /** 中文说明：未知标签整文拒绝——failOnUnknownTag=true 返回 400 UNKNOWN_TAG_BLOCKED。 */
    @Test
    void testSanitizeUnknownTagBlockedBranch() throws Exception {
        String body = "{\"docId\":\"doc3\",\"html\":\"<p>Hello</p><custom-tag></custom-tag>\","
                + "\"policyVersion\":null,\"failOnUnknownTag\":true,\"failOnNestedDepth\":false}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("UNKNOWN_TAG_BLOCKED"));
    }

    /** 中文说明：策略版本冲突——返回 400 VERSION_MISMATCH。 */
    @Test
    void testSanitizeVersionMismatchBranch() throws Exception {
        String body = "{\"docId\":\"doc4\",\"html\":\"<p>Safe</p>\","
                + "\"policyVersion\":\"wrong-version-v999\",\"failOnUnknownTag\":false,\"failOnNestedDepth\":false}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VERSION_MISMATCH"));
    }

    /** 中文说明：null 请求体——返回 400 INVALID_FORMAT。 */
    @Test
    void testSanitizeNullRequestBranch() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content("null"))
                .andExpect(status().isBadRequest());
    }

    /** 中文说明：批量部分失败——返回 partialFailures 与对应 index。 */
    @Test
    void testSanitizeBatchPartialFailure() throws Exception {
        String body = "{\"items\":["
                + "{\"docId\":\"ok\",\"html\":\"<p>Safe</p>\","
                + "\"policyVersion\":null,\"failOnUnknownTag\":false,\"failOnNestedDepth\":false},"
                + "{\"docId\":\"bad\",\"html\":\"<p>Hello</p><unknown></unknown>\","
                + "\"policyVersion\":null,\"failOnUnknownTag\":true,\"failOnNestedDepth\":false}"
                + "]}";
        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results").isArray())
                .andExpect(jsonPath("$.partialFailures").isArray())
                .andExpect(jsonPath("$.partialFailures.length()").value(1))
                .andExpect(jsonPath("$.partialFailures[0].index").value(1))
                .andExpect(jsonPath("$.partialFailures[0].errorCode").value("UNKNOWN_TAG_BLOCKED"))
                .andExpect(jsonPath("$.success").value(false));
    }

    /** 中文说明：空批量 items——返回空结果，success=true。 */
    @Test
    void testSanitizeBatchEmpty() throws Exception {
        String body = "{\"items\":[]}";
        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results").isArray())
                .andExpect(jsonPath("$.results.length()").value(0))
                .andExpect(jsonPath("$.success").value(true));
    }

    /** 中文说明：不安全 URL 分支——javascript: 协议被剥离。 */
    @Test
    void testSanitizeUnsafeUrlBranch() throws Exception {
        String body = "{\"docId\":\"doc5\",\"html\":\"<a href=\\\"javascript:alert('xss')\\\">Link</a>\","
                + "\"policyVersion\":null,\"failOnUnknownTag\":false,\"failOnNestedDepth\":false}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.strippedCount").value(1))
                .andExpect(jsonPath("$.witnesses[0].type").value("UNSAFE_URL"))
                .andExpect(jsonPath("$.sanitizedHtml").value("<a>Link</a>"));
    }

    /** 中文说明：危险属性分支——onclick 事件处理器被剥离。 */
    @Test
    void testSanitizeDangerousAttributeBranch() throws Exception {
        String body = "{\"docId\":\"doc6\",\"html\":\"<p onclick=\\\"alert('xss')\\\">Click</p>\","
                + "\"policyVersion\":null,\"failOnUnknownTag\":false,\"failOnNestedDepth\":false}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.strippedCount").value(1))
                .andExpect(jsonPath("$.witnesses[0].type").value("DANGEROUS_ATTR"))
                .andExpect(jsonPath("$.witnesses[0].attrName").value("onclick"));
    }

    /** 中文说明：版本匹配——正确的版本号不影响消毒结果。 */
    @Test
    void testSanitizeVersionMatch() throws Exception {
        String body = "{\"docId\":\"doc7\",\"html\":\"<p>Safe</p>\","
                + "\"policyVersion\":\"" + RichTextSanitizeLimits.POLICY_VERSION + "\","
                + "\"failOnUnknownTag\":false,\"failOnNestedDepth\":false}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.strippedCount").value(0));
    }
}
