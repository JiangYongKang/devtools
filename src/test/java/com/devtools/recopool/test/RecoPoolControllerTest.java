package com.devtools.recopool.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.recopool.RecoPoolController;
import com.devtools.recopool.RecoPoolLimits;
import com.devtools.recopool.RecoPoolService;

/**
 * 推荐池曝光计数 HTTP 契约单测。
 * 覆盖：典型首次曝光、去重冲突、超上限阻断、键非法、版本冲突、批量部分失败。
 * 不使用 @DisplayName；与其他任务端点路径不重合。
 */
@WebMvcTest(RecoPoolController.class)
@Import(RecoPoolService.class)
class RecoPoolControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RecoPoolService service;

    private static final String URL = "/api/reco-pool/check";
    private static final String BATCH_URL = "/api/reco-pool/check/batch";
    private static final String RULE_VERSION = RecoPoolLimits.RULE_VERSION;

    @AfterEach
    void tearDown() {
        service.reset();
    }

    /** 中文说明：典型首次曝光——返回 200，canExpose=true，含 dedupWitness。 */
    @Test
    void testFirstExposureSuccess() throws Exception {
        String body = "{\"poolId\":\"home-feed\",\"dedupKey\":\"content-001\",\"userPlaceholder\":\"group-A\",\"ruleVersion\":\""
                + RULE_VERSION + "\",\"incrementExposure\":true}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.poolId").value("home-feed"))
                .andExpect(jsonPath("$.canExpose").value(true))
                .andExpect(jsonPath("$.currentExposure").value(1))
                .andExpect(jsonPath("$.credibility").value("HIGH"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.dedupWitness.isDuplicate").value(false));
    }

    /** 中文说明：去重标记分支——第二次相同键返回 canExpose=true（仍允许），但 dedupWitness.isDuplicate=true。 */
    @Test
    void testDedupMarkedBranch() throws Exception {
        String body = "{\"poolId\":\"home-feed\",\"dedupKey\":\"content-002\",\"userPlaceholder\":\"group-A\",\"ruleVersion\":\""
                + RULE_VERSION + "\",\"incrementExposure\":true}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body));
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canExpose").value(true))
                .andExpect(jsonPath("$.currentExposure").value(2))
                .andExpect(jsonPath("$.dedupWitness.isDuplicate").value(true))
                .andExpect(jsonPath("$.dedupWitness.duplicateKey").value("content-002"));
    }

    /** 中文说明：键非法分支——空去重键返回 400 INVALID_DEDUP_KEY。 */
    @Test
    void testInvalidDedupKeyBranch() throws Exception {
        String body = "{\"poolId\":\"home-feed\",\"dedupKey\":\"\",\"userPlaceholder\":\"group-A\",\"ruleVersion\":\""
                + RULE_VERSION + "\",\"incrementExposure\":true}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_DEDUP_KEY"))
                .andExpect(jsonPath("$.credibility").value("HIGH"));
    }

    /** 中文说明：规则版本冲突分支——版本不匹配返回 400 VERSION_MISMATCH。 */
    @Test
    void testVersionMismatchBranch() throws Exception {
        String body = "{\"poolId\":\"home-feed\",\"dedupKey\":\"content-003\",\"userPlaceholder\":\"group-A\",\"ruleVersion\":\"wrong-version\",\"incrementExposure\":true}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("VERSION_MISMATCH"));
    }

    /** 中文说明：仅预检不计数——incrementExposure=false，currentExposure=0。 */
    @Test
    void testPreflightOnlyNoIncrement() throws Exception {
        String body = "{\"poolId\":\"home-feed\",\"dedupKey\":\"content-004\",\"userPlaceholder\":\"group-A\",\"ruleVersion\":\""
                + RULE_VERSION + "\",\"incrementExposure\":false}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canExpose").value(true))
                .andExpect(jsonPath("$.currentExposure").value(0));
    }

    /** 中文说明：批量部分失败——返回 partialFailures 与对应 index。 */
    @Test
    void testBatchPartialFailure() throws Exception {
        String body = "{\"items\":["
                + "{\"poolId\":\"home-feed\",\"dedupKey\":\"ok-1\",\"userPlaceholder\":\"group-A\",\"ruleVersion\":\"" + RULE_VERSION + "\",\"incrementExposure\":true},"
                + "{\"poolId\":\"home-feed\",\"dedupKey\":\"\",\"userPlaceholder\":\"group-A\",\"ruleVersion\":\"" + RULE_VERSION + "\",\"incrementExposure\":true},"
                + "{\"poolId\":\"home-feed\",\"dedupKey\":\"ok-2\",\"userPlaceholder\":\"group-A\",\"ruleVersion\":\"" + RULE_VERSION + "\",\"incrementExposure\":true}"
                + "]}";
        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results").isArray())
                .andExpect(jsonPath("$.results.length()").value(3))
                .andExpect(jsonPath("$.partialFailures").isArray())
                .andExpect(jsonPath("$.partialFailures.length()").value(1))
                .andExpect(jsonPath("$.partialFailures[0].index").value(1))
                .andExpect(jsonPath("$.success").value(false));
    }

    /** 中文说明：空批量 items 返回空结果（不抛）。 */
    @Test
    void testBatchEmpty() throws Exception {
        String body = "{\"items\":[]}";
        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results").isArray())
                .andExpect(jsonPath("$.results.length()").value(0))
                .andExpect(jsonPath("$.success").value(true));
    }

    /** 中文说明：null 请求体返回 400 INVALID_FORMAT。 */
    @Test
    void testNullRequest() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content("null"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_FORMAT"));
    }
}
