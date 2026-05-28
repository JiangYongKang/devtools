package com.devtools.amlalert.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.amlalert.AmlAlertController;
import com.devtools.amlalert.AmlAlertLimits;
import com.devtools.amlalert.AmlAlertService;

/**
 * 反洗钱大额交易识别 HTTP 契约单测。
 * 覆盖：典型达阈值标记、待人工复核、漏报 witness、重复标记、版本冲突、字段缺失、规则冲突、批量部分失败。
 * 不使用 @DisplayName；与其他任务端点路径不重合。
 */
@WebMvcTest(AmlAlertController.class)
@Import(AmlAlertService.class)
class AmlAlertControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private static final String URL = "/api/aml-alert/scan";
    private static final String BATCH_URL = "/api/aml-alert/scan/batch";

    /** 中文说明：典型达阈值自动标记成功——返回 DRAFT_MARKED / AUTO_MARKED 与漏报 witness。 */
    @Test
    void testScanAutoMarkSuccess() throws Exception {
        String body = "{"
                + "\"transactionId\":\"TXN_HTTP_001\","
                + "\"ruleVersion\":\"" + AmlAlertLimits.THRESHOLD_RULE_VERSION + "\","
                + "\"scanBatchId\":\"BATCH_HTTP_001\","
                + "\"transactionDate\":\"2024-01-15\","
                + "\"currency\":\"CNY\","
                + "\"transactionAmount\":600000.00,"
                + "\"dailyCumulativeAmount\":850000.00,"
                + "\"markingType\":\"AUTO_MARK\","
                + "\"transactionFields\":{\"transactionTime\":\"2024-01-15T10:30:00Z\"},"
                + "\"relatedPartyIds\":[],"
                + "\"reporter\":\"COMPLIANCE_SYS_01\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transactionId").value("TXN_HTTP_001"))
                .andExpect(jsonPath("$.thresholdBreached").value(true))
                .andExpect(jsonPath("$.draftStatus").value("DRAFT_MARKED"))
                .andExpect(jsonPath("$.draftSubStatus").value("AUTO_MARKED"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.ruleVersion").value(AmlAlertLimits.THRESHOLD_RULE_VERSION))
                .andExpect(jsonPath("$.failureWitnesses").isArray())
                .andExpect(jsonPath("$.failureWitnesses.length()").isNumber())
                .andExpect(jsonPath("$.failureWitnesses[0].kind").value("LARGE_TRANSACTION_THRESHOLD_BREACHED"))
                .andExpect(jsonPath("$.failureWitnesses[0].severity").value("CRITICAL"));
    }

    /** 中文说明：达阈值待人工复核分支——返回 DRAFT_PENDING / PENDING_REVIEW 子状态。 */
    @Test
    void testScanManualReviewBranch() throws Exception {
        String body = "{"
                + "\"transactionId\":\"TXN_HTTP_002\","
                + "\"ruleVersion\":\"" + AmlAlertLimits.THRESHOLD_RULE_VERSION + "\","
                + "\"scanBatchId\":\"BATCH_HTTP_001\","
                + "\"transactionDate\":\"2024-01-15\","
                + "\"currency\":\"CNY\","
                + "\"transactionAmount\":400000.00,"
                + "\"dailyCumulativeAmount\":650000.00,"
                + "\"markingType\":\"MANUAL_REVIEW\","
                + "\"transactionFields\":{},"
                + "\"relatedPartyIds\":[],"
                + "\"reporter\":\"COMPLIANCE_SYS_01\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.thresholdBreached").value(true))
                .andExpect(jsonPath("$.draftStatus").value("DRAFT_PENDING"))
                .andExpect(jsonPath("$.draftSubStatus").value("PENDING_REVIEW"))
                .andExpect(jsonPath("$.success").value(true));
    }

    /** 中文说明：漏报 witness 分支——验证 witness 必返回。 */
    @Test
    void testScanFailureWitnessBranch() throws Exception {
        String body = "{"
                + "\"transactionId\":\"TXN_HTTP_003\","
                + "\"ruleVersion\":\"" + AmlAlertLimits.THRESHOLD_RULE_VERSION + "\","
                + "\"scanBatchId\":\"BATCH_HTTP_001\","
                + "\"transactionDate\":\"2024-01-15\","
                + "\"currency\":\"CNY\","
                + "\"transactionAmount\":600000.00,"
                + "\"dailyCumulativeAmount\":850000.00,"
                + "\"markingType\":\"AUTO_MARK\","
                + "\"transactionFields\":{},"
                + "\"relatedPartyIds\":[],"
                + "\"reporter\":\"COMPLIANCE_SYS_01\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.thresholdBreached").value(true))
                .andExpect(jsonPath("$.failureWitnesses").isArray())
                .andExpect(jsonPath("$.failureWitnesses.length()").isNumber())
                .andExpect(jsonPath("$.failureWitnesses[0].thresholdValue").value(AmlAlertLimits.LARGE_TRANSACTION_THRESHOLD_CNY))
                .andExpect(jsonPath("$.failureWitnesses[0].actualValue").value(850000.0));
    }

    /** 中文说明：重复标记分支——验证 DRAFT_DUPLICATE 与重复 witness。 */
    @Test
    void testScanDuplicateMarkingBranch() throws Exception {
        String body = "{"
                + "\"transactionId\":\"TXN_HTTP_004\","
                + "\"ruleVersion\":\"" + AmlAlertLimits.THRESHOLD_RULE_VERSION + "\","
                + "\"scanBatchId\":\"BATCH_HTTP_001\","
                + "\"transactionDate\":\"2024-01-15\","
                + "\"currency\":\"CNY\","
                + "\"transactionAmount\":600000.00,"
                + "\"dailyCumulativeAmount\":850000.00,"
                + "\"markingType\":\"AUTO_MARK\","
                + "\"transactionFields\":{},"
                + "\"relatedPartyIds\":[],"
                + "\"reporter\":\"COMPLIANCE_SYS_01\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.draftStatus").value("DRAFT_MARKED"))
                .andExpect(jsonPath("$.duplicateWitnesses.length()").value(0));

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.draftStatus").value("DRAFT_DUPLICATE"))
                .andExpect(jsonPath("$.draftSubStatus").value("DUPLICATE_REGISTERED"))
                .andExpect(jsonPath("$.duplicateWitnesses").isArray())
                .andExpect(jsonPath("$.duplicateWitnesses.length()").isNumber())
                .andExpect(jsonPath("$.duplicateWitnesses[0].previousDraftStatus").value("DRAFT_MARKED"));
    }

    /** 中文说明：规则版本冲突分支——返回 400 RULE_VERSION_MISMATCH 错误体。 */
    @Test
    void testScanRuleVersionMismatchBranch() throws Exception {
        String body = "{"
                + "\"transactionId\":\"TXN_HTTP_005\","
                + "\"ruleVersion\":\"wrong-version-v0.0.1\","
                + "\"scanBatchId\":\"BATCH_HTTP_001\","
                + "\"transactionDate\":\"2024-01-15\","
                + "\"currency\":\"CNY\","
                + "\"transactionAmount\":600000.00,"
                + "\"dailyCumulativeAmount\":850000.00,"
                + "\"markingType\":\"AUTO_MARK\","
                + "\"transactionFields\":{},"
                + "\"relatedPartyIds\":[],"
                + "\"reporter\":\"COMPLIANCE_SYS_01\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("RULE_VERSION_MISMATCH"))
                .andExpect(jsonPath("$.extra.expectedVersion").value(AmlAlertLimits.THRESHOLD_RULE_VERSION))
                .andExpect(jsonPath("$.extra.actualVersion").value("wrong-version-v0.0.1"));
    }

    /** 中文说明：字段缺失分支——返回 400 MISSING_REQUIRED_FIELD 错误体。 */
    @Test
    void testScanMissingFieldBranch() throws Exception {
        String body = "{"
                + "\"transactionId\":\"TXN_HTTP_006\","
                + "\"ruleVersion\":\"" + AmlAlertLimits.THRESHOLD_RULE_VERSION + "\","
                + "\"scanBatchId\":\"BATCH_HTTP_001\","
                + "\"transactionDate\":\"2024-01-15\","
                + "\"currency\":\"\","
                + "\"transactionAmount\":600000.00,"
                + "\"dailyCumulativeAmount\":850000.00,"
                + "\"markingType\":\"AUTO_MARK\","
                + "\"transactionFields\":{},"
                + "\"relatedPartyIds\":[],"
                + "\"reporter\":\"COMPLIANCE_SYS_01\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("MISSING_REQUIRED_FIELD"));
    }

    /** 中文说明：规则冲突分支——非法 markingType 返回 400 THRESHOLD_RULE_CONFLICT。 */
    @Test
    void testScanThresholdRuleConflictBranch() throws Exception {
        String body = "{"
                + "\"transactionId\":\"TXN_HTTP_007\","
                + "\"ruleVersion\":\"" + AmlAlertLimits.THRESHOLD_RULE_VERSION + "\","
                + "\"scanBatchId\":\"BATCH_HTTP_001\","
                + "\"transactionDate\":\"2024-01-15\","
                + "\"currency\":\"CNY\","
                + "\"transactionAmount\":600000.00,"
                + "\"dailyCumulativeAmount\":850000.00,"
                + "\"markingType\":\"INVALID_TYPE\","
                + "\"transactionFields\":{},"
                + "\"relatedPartyIds\":[],"
                + "\"reporter\":\"COMPLIANCE_SYS_01\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("THRESHOLD_RULE_CONFLICT"));
    }

    /** 中文说明：批量部分失败分支——返回 partialFailures 与对应 index。 */
    @Test
    void testScanBatchPartialFailure() throws Exception {
        String body = "{\"items\":["
                + "{"
                + "\"transactionId\":\"TXN_OK\","
                + "\"ruleVersion\":\"" + AmlAlertLimits.THRESHOLD_RULE_VERSION + "\","
                + "\"scanBatchId\":\"BATCH_HTTP_002\","
                + "\"transactionDate\":\"2024-01-15\","
                + "\"currency\":\"CNY\","
                + "\"transactionAmount\":600000.00,"
                + "\"dailyCumulativeAmount\":850000.00,"
                + "\"markingType\":\"AUTO_MARK\","
                + "\"transactionFields\":{},"
                + "\"relatedPartyIds\":[],"
                + "\"reporter\":\"COMPLIANCE_SYS_01\""
                + "},"
                + "{"
                + "\"transactionId\":\"TXN_BAD\","
                + "\"ruleVersion\":\"wrong-version\","
                + "\"scanBatchId\":\"BATCH_HTTP_002\","
                + "\"transactionDate\":\"2024-01-15\","
                + "\"currency\":\"CNY\","
                + "\"transactionAmount\":600000.00,"
                + "\"dailyCumulativeAmount\":850000.00,"
                + "\"markingType\":\"AUTO_MARK\","
                + "\"transactionFields\":{},"
                + "\"relatedPartyIds\":[],"
                + "\"reporter\":\"COMPLIANCE_SYS_01\""
                + "}"
                + "]}";
        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results").isArray())
                .andExpect(jsonPath("$.results.length()").value(2))
                .andExpect(jsonPath("$.results[0].draftStatus").value("DRAFT_MARKED"))
                .andExpect(jsonPath("$.results[1]").doesNotExist())
                .andExpect(jsonPath("$.partialFailures").isArray())
                .andExpect(jsonPath("$.partialFailures.length()").value(1))
                .andExpect(jsonPath("$.partialFailures[0].index").value(1))
                .andExpect(jsonPath("$.partialFailures[0].errorCode").value("RULE_VERSION_MISMATCH"));
    }

    /** 中文说明：边界阈值分支——等于阈值触发标记。 */
    @Test
    void testScanBoundaryThreshold() throws Exception {
        String body = "{"
                + "\"transactionId\":\"TXN_HTTP_008\","
                + "\"ruleVersion\":\"" + AmlAlertLimits.THRESHOLD_RULE_VERSION + "\","
                + "\"scanBatchId\":\"BATCH_HTTP_003\","
                + "\"transactionDate\":\"2024-01-15\","
                + "\"currency\":\"CNY\","
                + "\"transactionAmount\":" + AmlAlertLimits.LARGE_TRANSACTION_THRESHOLD_CNY + ","
                + "\"dailyCumulativeAmount\":" + AmlAlertLimits.LARGE_TRANSACTION_THRESHOLD_CNY + ","
                + "\"markingType\":\"AUTO_MARK\","
                + "\"transactionFields\":{},"
                + "\"relatedPartyIds\":[],"
                + "\"reporter\":\"COMPLIANCE_SYS_01\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.thresholdBreached").value(true))
                .andExpect(jsonPath("$.failureWitnesses.length()").isNumber());
    }

    /** 中文说明：外币折算分支——验证转换汇率与阈值比较。 */
    @Test
    void testScanForeignCurrency() throws Exception {
        String body = "{"
                + "\"transactionId\":\"TXN_HTTP_009\","
                + "\"ruleVersion\":\"" + AmlAlertLimits.THRESHOLD_RULE_VERSION + "\","
                + "\"scanBatchId\":\"BATCH_HTTP_003\","
                + "\"transactionDate\":\"2024-01-15\","
                + "\"currency\":\"USD\","
                + "\"transactionAmount\":150000.00,"
                + "\"dailyCumulativeAmount\":150000.00,"
                + "\"markingType\":\"AUTO_MARK\","
                + "\"transactionFields\":{},"
                + "\"relatedPartyIds\":[],"
                + "\"reporter\":\"COMPLIANCE_SYS_01\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.thresholdBreached").value(true))
                .andExpect(jsonPath("$.conversionCurrency").value("CNY"))
                .andExpect(jsonPath("$.conversionRate").value(AmlAlertLimits.CURRENCY_CONVERSION_RATE_PLACEHOLDER))
                .andExpect(jsonPath("$.failureWitnesses[0].thresholdRule").value("THRESHOLD_FOREIGN_DAILY"));
    }

    /** 中文说明：空请求体返回 400 INVALID_REQUEST。 */
    @Test
    void testScanNullRequest() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(""))
                .andExpect(status().isBadRequest());
    }
}
