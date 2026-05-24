package com.devtools.promrule.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.promrule.PromRuleController;
import com.devtools.promrule.PromRuleService;

/**
 * Prometheus 规则解析 HTTP 契约单测。
 * 覆盖：典型 rate 规则成功响应、高 cardinality 警告分支、未知函数警告、批量部分失败。
 * 禁止使用 @DisplayName。
 */
@WebMvcTest(PromRuleController.class)
@Import(PromRuleService.class)
class PromRuleControllerTest {

    @Autowired
    private MockMvc mockMvc;

    /** 中文说明：API 契约——典型 rate 规则成功响应验证。 */
    @Test
    void testApiContractRateRule() throws Exception {
        String expr = "sum by (job) (rate(http_requests_total{job=\"api\", status=~\"5..\"}[5m]))";
        String requestBody = "{"
                + "\"ruleId\":\"high-error-rate\","
                + "\"exprText\":\"" + expr.replace("\"", "\\\"") + "\","
                + "\"ruleType\":\"ALERTING\","
                + "\"failOnError\":false"
                + "}";

        mockMvc.perform(post("/api/prom-rule/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ruleId").value("high-error-rate"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.exprSummary.metricName").value("http_requests_total"))
                .andExpect(jsonPath("$.exprSummary.timeWindow").value("5m"))
                .andExpect(jsonPath("$.exprSummary.aggregateBy[0]").value("job"))
                .andExpect(jsonPath("$.labelMatchers[?(@.labelName=='job')].operator")
                        .value(org.hamcrest.Matchers.hasItem("=")))
                .andExpect(jsonPath("$.labelMatchers[?(@.labelName=='status')].operator")
                        .value(org.hamcrest.Matchers.hasItem("=~")))
                .andExpect(jsonPath("$.functionWitnesses[?(@.functionName=='rate')].category")
                        .value(org.hamcrest.Matchers.hasItem("区间速率")))
                .andExpect(jsonPath("$.functionWitnesses[?(@.functionName=='sum')].category")
                        .value(org.hamcrest.Matchers.hasItem("聚合函数")));
    }

    /** 中文说明：API 契约——高 cardinality 警告分支验证。 */
    @Test
    void testApiContractHighCardinalityWarning() throws Exception {
        String expr = "up";
        String requestBody = "{"
                + "\"ruleId\":\"up-check\","
                + "\"exprText\":\"" + expr + "\","
                + "\"ruleType\":\"ALERTING\","
                + "\"failOnError\":false"
                + "}";

        mockMvc.perform(post("/api/prom-rule/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.diagnostics[?(@.code=='HIGH_CARDINALITY')].severity")
                        .value(org.hamcrest.Matchers.hasItem("WARNING")))
                .andExpect(jsonPath("$.diagnostics[?(@.code=='HIGH_CARDINALITY')].message")
                        .value(org.hamcrest.Matchers.hasItem(
                                org.hamcrest.Matchers.containsString("未指定任何 label matcher"))));
    }

    /** 中文说明：API 契约——未知函数警告分支验证。 */
    @Test
    void testApiContractUnknownFunctionWarning() throws Exception {
        String expr = "magic_function(http_requests_total[5m])";
        String requestBody = "{"
                + "\"ruleId\":\"magic-rule\","
                + "\"exprText\":\"" + expr + "\","
                + "\"ruleType\":\"ALERTING\","
                + "\"failOnError\":false"
                + "}";

        mockMvc.perform(post("/api/prom-rule/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.diagnostics[?(@.code=='UNSUPPORTED_SYNTAX')].severity")
                        .value(org.hamcrest.Matchers.hasItem("WARNING")))
                .andExpect(jsonPath("$.functionWitnesses[0].functionName").value("magic_function"))
                .andExpect(jsonPath("$.functionWitnesses[0].category").value("未知"));
    }

    /** 中文说明：API 契约——空表达式返回 400 错误体。 */
    @Test
    void testApiContractEmptyExprError() throws Exception {
        String requestBody = "{"
                + "\"ruleId\":\"empty-rule\","
                + "\"exprText\":\"\","
                + "\"ruleType\":\"ALERTING\","
                + "\"failOnError\":false"
                + "}";

        mockMvc.perform(post("/api/prom-rule/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"))
                .andExpect(jsonPath("$.message").exists())
                .andExpect(jsonPath("$.functionTableVersion").exists());
    }

    /** 中文说明：API 契约——批量部分失败响应验证。 */
    @Test
    void testApiContractBatchPartialFailure() throws Exception {
        String okExpr = "rate(http_requests_total{job=\"api\"}[5m])";
        String okExprEscaped = okExpr.replace("\"", "\\\"");
        String requestBody = "{"
                + "\"items\":["
                + "{\"ruleId\":\"ok\",\"exprText\":\"" + okExprEscaped + "\",\"ruleType\":\"ALERTING\",\"failOnError\":false},"
                + "{\"ruleId\":\"bad\",\"exprText\":\"\",\"ruleType\":\"ALERTING\",\"failOnError\":false},"
                + "{\"ruleId\":\"ok2\",\"exprText\":\"sum by (instance) (up)\",\"ruleType\":\"ALERTING\",\"failOnError\":false}"
                + "]"
                + "}";

        mockMvc.perform(post("/api/prom-rule/analyze/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].ruleId").value("ok"))
                .andExpect(jsonPath("$.results[1]").isEmpty())
                .andExpect(jsonPath("$.results[2].ruleId").value("ok2"))
                .andExpect(jsonPath("$.partialFailures[0].index").value(1))
                .andExpect(jsonPath("$.partialFailures[0].errorCode").value("NULL_INPUT"))
                .andExpect(jsonPath("$.success").value(false));
    }

    /** 中文说明：API 契约——子查询检测验证。 */
    @Test
    void testApiContractSubquery() throws Exception {
        String expr = "rate(http_requests_total[5m:1m])";
        String requestBody = "{"
                + "\"ruleId\":\"subquery-rule\","
                + "\"exprText\":\"" + expr + "\","
                + "\"ruleType\":\"ALERTING\","
                + "\"failOnError\":false"
                + "}";

        mockMvc.perform(post("/api/prom-rule/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exprSummary.hasSubquery").value(true))
                .andExpect(jsonPath("$.exprSummary.metricName").value("http_requests_total"));
    }

    /** 中文说明：API 契约——recording rule 策略验证。 */
    @Test
    void testApiContractRecordingRule() throws Exception {
        String expr = "sum by (job) (rate(http_requests_total[5m]))";
        String exprEscaped = expr.replace("\"", "\\\"");
        String requestBody = "{"
                + "\"ruleId\":\"job_request_rate\","
                + "\"exprText\":\"" + exprEscaped + "\","
                + "\"ruleType\":\"RECORDING\","
                + "\"failOnError\":false"
                + "}";

        mockMvc.perform(post("/api/prom-rule/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.diagnostics[?(@.code=='RECORDING_RULE')].severity")
                        .value(org.hamcrest.Matchers.hasItem("INFO")));
    }

    /** 中文说明：API 契约——increase 函数验证。 */
    @Test
    void testApiContractIncreaseFunction() throws Exception {
        String expr = "increase(http_requests_total{job=\"api\"}[1h])";
        String exprEscaped = expr.replace("\"", "\\\"");
        String requestBody = "{"
                + "\"ruleId\":\"hourly-increase\","
                + "\"exprText\":\"" + exprEscaped + "\","
                + "\"ruleType\":\"ALERTING\","
                + "\"failOnError\":false"
                + "}";

        mockMvc.perform(post("/api/prom-rule/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.functionWitnesses[0].functionName").value("increase"))
                .andExpect(jsonPath("$.functionWitnesses[0].category").value("区间速率"))
                .andExpect(jsonPath("$.exprSummary.timeWindow").value("1h"));
    }
}
