package com.devtools.installmentplan.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.installmentplan.InstallmentPlanController;
import com.devtools.installmentplan.InstallmentPlanLimits;
import com.devtools.installmentplan.InstallmentPlanService;

/**
 * 分期计划 HTTP 契约单测。
 * 覆盖：典型闭合计划、差额 witness、利率违规、期次超限、规则版本冲突、批量部分失败。
 * 禁止使用 @DisplayName。
 */
@WebMvcTest(InstallmentPlanController.class)
@Import(InstallmentPlanService.class)
class InstallmentPlanControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private static final String URL = "/api/installment-plan/generate";
    private static final String BATCH_URL = "/api/installment-plan/generate/batch";
    private static final String RULE_V = InstallmentPlanLimits.PLAN_RULE_VERSION;

    /** 中文说明：典型等额本金闭合计划——3 期、本金 10000、年化 12%，返回 200。 */
    @Test
    void testGenerateEqualPrincipalSuccess() throws Exception {
        String body = "{\"orderId\":\"ORD_C01\",\"totalPrincipal\":\"10000\","
                + "\"periodCount\":3,\"annualRate\":\"0.12\","
                + "\"repaymentMethod\":\"EQUAL_PRINCIPAL\","
                + "\"ruleVersion\":\"" + RULE_V + "\","
                + "\"idempotencyKey\":\"IDEM_C01\"}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value("ORD_C01"))
                .andExpect(jsonPath("$.source").value("CREATED"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.periods.length()").value(3))
                .andExpect(jsonPath("$.sumCheck.closed").value(true))
                .andExpect(jsonPath("$.planRuleVersion").value(RULE_V));
    }

    /** 中文说明：典型等额本息闭合计划——3 期、本金 10000、年化 12%，返回 200。 */
    @Test
    void testGenerateEqualPaymentSuccess() throws Exception {
        String body = "{\"orderId\":\"ORD_C02\",\"totalPrincipal\":\"10000\","
                + "\"periodCount\":3,\"annualRate\":\"0.12\","
                + "\"repaymentMethod\":\"EQUAL_PAYMENT\","
                + "\"ruleVersion\":\"" + RULE_V + "\","
                + "\"idempotencyKey\":\"IDEM_C02\"}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value("ORD_C02"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.periods.length()").value(3));
    }

    /** 中文说明：利率违规——年化 30% 超出上限，返回 400 INTEREST_RATE_EXCEEDED。 */
    @Test
    void testInterestRateExceeded() throws Exception {
        String body = "{\"orderId\":\"ORD_C03\",\"totalPrincipal\":\"10000\","
                + "\"periodCount\":3,\"annualRate\":\"0.30\","
                + "\"repaymentMethod\":\"EQUAL_PRINCIPAL\","
                + "\"ruleVersion\":\"" + RULE_V + "\","
                + "\"idempotencyKey\":\"IDEM_C03\"}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INTEREST_RATE_EXCEEDED"));
    }

    /** 中文说明：期次超限——periodCount=61，返回 400 PERIOD_EXCEEDED。 */
    @Test
    void testPeriodExceeded() throws Exception {
        String body = "{\"orderId\":\"ORD_C04\",\"totalPrincipal\":\"10000\","
                + "\"periodCount\":61,\"annualRate\":\"0.12\","
                + "\"repaymentMethod\":\"EQUAL_PRINCIPAL\","
                + "\"ruleVersion\":\"" + RULE_V + "\","
                + "\"idempotencyKey\":\"IDEM_C04\"}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("PERIOD_EXCEEDED"));
    }

    /** 中文说明：规则版本冲突——ruleVersion 不匹配，返回 400 RULE_VERSION_MISMATCH。 */
    @Test
    void testRuleVersionMismatch() throws Exception {
        String body = "{\"orderId\":\"ORD_C05\",\"totalPrincipal\":\"10000\","
                + "\"periodCount\":3,\"annualRate\":\"0.12\","
                + "\"repaymentMethod\":\"EQUAL_PRINCIPAL\","
                + "\"ruleVersion\":\"wrong-version\","
                + "\"idempotencyKey\":\"IDEM_C05\"}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("RULE_VERSION_MISMATCH"));
    }

    /** 中文说明：字段非法——totalPrincipal 为非数字，返回 400 FIELD_ILLEGAL。 */
    @Test
    void testFieldIllegal() throws Exception {
        String body = "{\"orderId\":\"ORD_C06\",\"totalPrincipal\":\"abc\","
                + "\"periodCount\":3,\"annualRate\":\"0.12\","
                + "\"repaymentMethod\":\"EQUAL_PRINCIPAL\","
                + "\"ruleVersion\":\"" + RULE_V + "\","
                + "\"idempotencyKey\":\"IDEM_C06\"}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("FIELD_ILLEGAL"));
    }

    /** 中文说明：批量部分失败——一条成功一条利率违规，返回 partialFailures。 */
    @Test
    void testBatchPartialFailure() throws Exception {
        String body = "{\"items\":["
                + "{\"orderId\":\"ORD_C07\",\"totalPrincipal\":\"10000\","
                + "\"periodCount\":3,\"annualRate\":\"0.12\","
                + "\"repaymentMethod\":\"EQUAL_PRINCIPAL\","
                + "\"ruleVersion\":\"" + RULE_V + "\","
                + "\"idempotencyKey\":\"IDEM_C07\"},"
                + "{\"orderId\":\"ORD_C08\",\"totalPrincipal\":\"10000\","
                + "\"periodCount\":3,\"annualRate\":\"0.30\","
                + "\"repaymentMethod\":\"EQUAL_PRINCIPAL\","
                + "\"ruleVersion\":\"" + RULE_V + "\","
                + "\"idempotencyKey\":\"IDEM_C08\"}"
                + "]}";
        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results").isArray())
                .andExpect(jsonPath("$.partialFailures").isArray())
                .andExpect(jsonPath("$.partialFailures.length()").value(1))
                .andExpect(jsonPath("$.partialFailures[0].index").value(1))
                .andExpect(jsonPath("$.partialFailures[0].errorCode").value("INTEREST_RATE_EXCEEDED"));
    }

    /** 中文说明：空批量 items 返回空结果（不抛）。 */
    @Test
    void testBatchEmpty() throws Exception {
        String body = "{\"items\":[]}";
        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results").isArray())
                .andExpect(jsonPath("$.results.length()").value(0));
    }

    /** 中文说明：null 请求返回 400 INVALID_REQUEST。 */
    @Test
    void testNullRequest() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(""))
                .andExpect(status().isBadRequest());
    }

    /** 中文说明：差额 witness 在响应中出现——本金 10001 分 3 期等额本金。 */
    @Test
    void testDiscrepancyWitnessInResponse() throws Exception {
        String body = "{\"orderId\":\"ORD_C09\",\"totalPrincipal\":\"10001\","
                + "\"periodCount\":3,\"annualRate\":\"0.12\","
                + "\"repaymentMethod\":\"EQUAL_PRINCIPAL\","
                + "\"ruleVersion\":\"" + RULE_V + "\","
                + "\"idempotencyKey\":\"IDEM_C09\"}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sumCheck").exists())
                .andExpect(jsonPath("$.discrepancyWitnesses").isArray());
    }

    /** 中文说明：期次明细包含 prepaymentPlaceholder。 */
    @Test
    void testPrepaymentPlaceholderInPeriod() throws Exception {
        String body = "{\"orderId\":\"ORD_C10\",\"totalPrincipal\":\"10000\","
                + "\"periodCount\":3,\"annualRate\":\"0.12\","
                + "\"repaymentMethod\":\"EQUAL_PRINCIPAL\","
                + "\"ruleVersion\":\"" + RULE_V + "\","
                + "\"idempotencyKey\":\"IDEM_C10\"}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periods[0].prepaymentPlaceholder")
                        .value(InstallmentPlanLimits.PREPAYMENT_PLACEHOLDER));
    }

    /** 中文说明：批量条数超限——33 条返回 413 BATCH_SIZE_EXCEEDED。 */
    @Test
    void testBatchSizeExceeded() throws Exception {
        StringBuilder items = new StringBuilder("[");
        for (int i = 0; i < 33; i++) {
            if (i > 0) items.append(",");
            items.append("{\"orderId\":\"ORD_C11_").append(i).append("\","
                    + "\"totalPrincipal\":\"10000\","
                    + "\"periodCount\":3,\"annualRate\":\"0.12\","
                    + "\"repaymentMethod\":\"EQUAL_PRINCIPAL\","
                    + "\"ruleVersion\":\"").append(RULE_V).append("\","
                    + "\"idempotencyKey\":\"IDEM_C11_").append(i).append("\"}");
        }
        items.append("]");
        String body = "{\"items\":" + items + "}";
        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.errorCode").value("BATCH_SIZE_EXCEEDED"));
    }
}
