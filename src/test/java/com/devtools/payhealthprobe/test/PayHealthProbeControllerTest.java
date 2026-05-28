package com.devtools.payhealthprobe.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.payhealthprobe.PayHealthProbeController;
import com.devtools.payhealthprobe.PayHealthProbeLimits;
import com.devtools.payhealthprobe.PayHealthProbeService;

/**
 * 支付渠道健康探针 HTTP 契约单测。
 * 覆盖：典型健康聚合、全探针失效、规则版本冲突、批量部分失败、窗口不足分支。
 * 不使用 @DisplayName；与其他任务端点路径不重合。
 */
@WebMvcTest(PayHealthProbeController.class)
@Import(PayHealthProbeService.class)
class PayHealthProbeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private static final String URL = "/api/pay-health-probe/aggregate";
    private static final String BATCH_URL = "/api/pay-health-probe/aggregate/batch";

    /** 中文说明：典型健康聚合成功——所有探针正常，返回 HEALTHY 档位。 */
    @Test
    void testAggregateHealthySuccess() throws Exception {
        String body = "{"
                + "\"channelId\":\"CHANNEL_A\","
                + "\"ruleVersion\":\"" + PayHealthProbeLimits.HEALTH_RULE_VERSION + "\","
                + "\"probes\":["
                + "{\"probeType\":\"PAYMENT_API\",\"sampleCount\":5000,\"latencyP50Ms\":50,\"latencyP99Ms\":100,\"errorRate\":0.001,\"probeAvailable\":true},"
                + "{\"probeType\":\"REFUND_API\",\"sampleCount\":2000,\"latencyP50Ms\":60,\"latencyP99Ms\":120,\"errorRate\":0.002,\"probeAvailable\":true}"
                + "],"
                + "\"aggregationBatchId\":\"BATCH_001\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.channelId").value("CHANNEL_A"))
                .andExpect(jsonPath("$.healthLevel").value("HEALTHY"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.ruleVersion").value(PayHealthProbeLimits.HEALTH_RULE_VERSION))
                .andExpect(jsonPath("$.windowMinutes").value(PayHealthProbeLimits.AGGREGATION_WINDOW_MINUTES))
                .andExpect(jsonPath("$.availableProbeCount").value(2));
    }

    /** 中文说明：全探针失效分支——返回 400 ALL_PROBES_FAILED 错误体。 */
    @Test
    void testAggregateAllProbesFailedBranch() throws Exception {
        String body = "{"
                + "\"channelId\":\"CHANNEL_B\","
                + "\"ruleVersion\":\"" + PayHealthProbeLimits.HEALTH_RULE_VERSION + "\","
                + "\"probes\":["
                + "{\"probeType\":\"PAYMENT_API\",\"sampleCount\":0,\"latencyP50Ms\":0,\"latencyP99Ms\":0,\"errorRate\":0,\"probeAvailable\":false},"
                + "{\"probeType\":\"REFUND_API\",\"sampleCount\":0,\"latencyP50Ms\":0,\"latencyP99Ms\":0,\"errorRate\":0,\"probeAvailable\":false}"
                + "],"
                + "\"aggregationBatchId\":\"BATCH_002\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("ALL_PROBES_FAILED"));
    }

    /** 中文说明：规则版本冲突分支——返回 400 RULE_VERSION_MISMATCH 错误体。 */
    @Test
    void testAggregateRuleVersionMismatchBranch() throws Exception {
        String body = "{"
                + "\"channelId\":\"CHANNEL_C\","
                + "\"ruleVersion\":\"wrong-version-v0.0.1\","
                + "\"probes\":[],"
                + "\"aggregationBatchId\":\"BATCH_003\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("RULE_VERSION_MISMATCH"));
    }

    /** 中文说明：窗口不足分支——返回 INDETERMINATE 档位与低 completionRatio。 */
    @Test
    void testAggregateWindowInsufficientBranch() throws Exception {
        String body = "{"
                + "\"channelId\":\"CHANNEL_D\","
                + "\"ruleVersion\":\"" + PayHealthProbeLimits.HEALTH_RULE_VERSION + "\","
                + "\"probes\":["
                + "{\"probeType\":\"PAYMENT_API\",\"sampleCount\":5,\"latencyP50Ms\":50,\"latencyP99Ms\":100,\"errorRate\":0.001,\"probeAvailable\":true}"
                + "],"
                + "\"aggregationBatchId\":\"BATCH_004\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.healthLevel").value("INDETERMINATE"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.completionRatio").isNumber());
    }

    /** 中文说明：批量部分失败分支——返回 partialFailures 与对应 index。 */
    @Test
    void testAggregateBatchPartialFailure() throws Exception {
        String body = "{\"items\":["
                + "{"
                + "\"channelId\":\"CHANNEL_OK\","
                + "\"ruleVersion\":\"" + PayHealthProbeLimits.HEALTH_RULE_VERSION + "\","
                + "\"probes\":[{\"probeType\":\"PAYMENT_API\",\"sampleCount\":5000,\"latencyP50Ms\":50,\"latencyP99Ms\":100,\"errorRate\":0.001,\"probeAvailable\":true}],"
                + "\"aggregationBatchId\":\"BATCH_005\""
                + "},"
                + "{"
                + "\"channelId\":\"CHANNEL_BAD\","
                + "\"ruleVersion\":\"wrong-version\","
                + "\"probes\":[],"
                + "\"aggregationBatchId\":\"BATCH_005\""
                + "}"
                + "]}";
        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results").isArray())
                .andExpect(jsonPath("$.results.length()").value(2))
                .andExpect(jsonPath("$.results[0].healthLevel").value("HEALTHY"))
                .andExpect(jsonPath("$.results[1]").doesNotExist())
                .andExpect(jsonPath("$.partialFailures").isArray())
                .andExpect(jsonPath("$.partialFailures.length()").value(1))
                .andExpect(jsonPath("$.partialFailures[0].index").value(1))
                .andExpect(jsonPath("$.partialFailures[0].errorCode").value("RULE_VERSION_MISMATCH"));
    }

    /** 中文说明：错误率临界越界——返回 CRITICAL 档位与 ERROR witness。 */
    @Test
    void testAggregateCriticalErrorRate() throws Exception {
        String body = "{"
                + "\"channelId\":\"CHANNEL_E\","
                + "\"ruleVersion\":\"" + PayHealthProbeLimits.HEALTH_RULE_VERSION + "\","
                + "\"probes\":["
                + "{\"probeType\":\"PAYMENT_API\",\"sampleCount\":5000,\"latencyP50Ms\":50,\"latencyP99Ms\":100,\"errorRate\":0.06,\"probeAvailable\":true}"
                + "],"
                + "\"aggregationBatchId\":\"BATCH_006\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.healthLevel").value("CRITICAL"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.failureWitnesses").isArray())
                .andExpect(jsonPath("$.failureWitnesses.length()").isNumber())
                .andExpect(jsonPath("$.failureWitnesses[0].kind").value("ERROR_RATE_CRITICAL"))
                .andExpect(jsonPath("$.failureWitnesses[0].severity").value("ERROR"));
    }

    /** 中文说明：降级建议占位——验证 autoExecutable=false 与建议内容。 */
    @Test
    void testAggregateDegradationSuggestions() throws Exception {
        String body = "{"
                + "\"channelId\":\"CHANNEL_F\","
                + "\"ruleVersion\":\"" + PayHealthProbeLimits.HEALTH_RULE_VERSION + "\","
                + "\"probes\":["
                + "{\"probeType\":\"PAYMENT_API\",\"sampleCount\":5000,\"latencyP50Ms\":50,\"latencyP99Ms\":100,\"errorRate\":0.06,\"probeAvailable\":true}"
                + "],"
                + "\"aggregationBatchId\":\"BATCH_007\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.degradationSuggestions").isArray())
                .andExpect(jsonPath("$.degradationSuggestions.length()").isNumber())
                .andExpect(jsonPath("$.degradationSuggestions[0].autoExecutable").value(false));
    }

    /** 中文说明：空请求体返回 400 INVALID_REQUEST。 */
    @Test
    void testAggregateNullRequest() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(""))
                .andExpect(status().isBadRequest());
    }
}
