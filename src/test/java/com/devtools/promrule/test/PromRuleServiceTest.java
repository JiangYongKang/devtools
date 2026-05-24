package com.devtools.promrule.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.promrule.PromRuleApiRequest;
import com.devtools.promrule.PromRuleService;

/**
 * Prometheus 规则解析服务核心单测。
 * 覆盖：rate/聚合摘要、label matcher 列表、高 cardinality 警告、未知函数警告、子查询检测。
 * 禁止使用 @DisplayName。
 * 不得以仅 up==0 跳过聚合函数边界。
 */
class PromRuleServiceTest {

    private final PromRuleService service = new PromRuleService();

    /** 中文说明：典型 rate 规则——函数 witness、时间窗口、label matcher 提取。 */
    @Test
    void testRateRuleSummary() {
        String expr = "rate(http_requests_total{job=\"api\", status=~\"5..\"}[5m])";
        PromRuleService.AnalysisResult r = service.analyze(
                "rule1", expr, PromRuleApiRequest.RuleType.ALERTING, false);
        assertTrue(r.success());
        assertEquals("http_requests_total", r.exprSummary().metricName());
        assertEquals("5m", r.exprSummary().timeWindow());
        assertFalse(r.exprSummary().hasSubquery());
        assertTrue(r.functionWitnesses().stream().anyMatch(w ->
                "rate".equals(w.functionName()) && "区间速率".equals(w.category())));
        assertEquals(2, r.labelMatchers().size());
        assertEquals("job", r.labelMatchers().get(0).labelName());
        assertEquals("=", r.labelMatchers().get(0).operator());
        assertEquals("api", r.labelMatchers().get(0).value());
        assertFalse(r.labelMatchers().get(0).isRegex());
        assertEquals("status", r.labelMatchers().get(1).labelName());
        assertEquals("=~", r.labelMatchers().get(1).operator());
        assertTrue(r.labelMatchers().get(1).isRegex());
    }

    /** 中文说明：sum by 聚合——aggregateBy 维度提取。 */
    @Test
    void testSumByAggregation() {
        String expr = "sum by (job, instance) (rate(http_requests_total[5m]))";
        PromRuleService.AnalysisResult r = service.analyze(
                "rule2", expr, PromRuleApiRequest.RuleType.ALERTING, false);
        assertTrue(r.success());
        assertTrue(r.functionWitnesses().stream().anyMatch(w ->
                "sum".equals(w.functionName()) && "聚合函数".equals(w.category())));
        assertTrue(r.functionWitnesses().stream().anyMatch(w ->
                "rate".equals(w.functionName())));
        assertEquals(2, r.exprSummary().aggregateBy().size());
        assertTrue(r.exprSummary().aggregateBy().contains("job"));
        assertTrue(r.exprSummary().aggregateBy().contains("instance"));
    }

    /** 中文说明：avg without 聚合——aggregateWithout 维度提取。 */
    @Test
    void testAvgWithoutAggregation() {
        String expr = "avg without (instance) (rate(http_requests_total[5m]))";
        PromRuleService.AnalysisResult r = service.analyze(
                "rule3", expr, PromRuleApiRequest.RuleType.ALERTING, false);
        assertTrue(r.success());
        assertTrue(r.functionWitnesses().stream().anyMatch(w ->
                "avg".equals(w.functionName()) && "聚合函数".equals(w.category())));
        assertEquals(1, r.exprSummary().aggregateWithout().size());
        assertTrue(r.exprSummary().aggregateWithout().contains("instance"));
    }

    /** 中文说明：复杂 label matcher——多个标签、正则、不等匹配。 */
    @Test
    void testComplexLabelMatchers() {
        String expr = "http_requests_total{"
                + "job=\"api\","
                + "instance!=\"localhost:9090\","
                + "status=~\"2..|3..\","
                + "method!~\"GET|POST\""
                + "}";
        PromRuleService.AnalysisResult r = service.analyze(
                "rule4", expr, PromRuleApiRequest.RuleType.ALERTING, false);
        assertTrue(r.success());
        assertEquals(4, r.labelMatchers().size());
        assertTrue(r.labelMatchers().stream().anyMatch(m ->
                "job".equals(m.labelName()) && "=".equals(m.operator()) && !m.isRegex()));
        assertTrue(r.labelMatchers().stream().anyMatch(m ->
                "instance".equals(m.labelName()) && "!=".equals(m.operator()) && !m.isRegex()));
        assertTrue(r.labelMatchers().stream().anyMatch(m ->
                "status".equals(m.labelName()) && "=~".equals(m.operator()) && m.isRegex()));
        assertTrue(r.labelMatchers().stream().anyMatch(m ->
                "method".equals(m.labelName()) && "!~".equals(m.operator()) && m.isRegex()));
    }

    /** 中文说明：高 cardinality 警告——无 label matcher 的裸指标。 */
    @Test
    void testHighCardinalityNoMatcher() {
        String expr = "up";
        PromRuleService.AnalysisResult r = service.analyze(
                "rule5", expr, PromRuleApiRequest.RuleType.ALERTING, false);
        assertTrue(r.success());
        assertTrue(r.diagnostics().stream().anyMatch(d ->
                "HIGH_CARDINALITY".equals(d.code()) && "WARNING".equals(d.severity())));
        assertTrue(r.diagnostics().stream().anyMatch(d ->
                d.message().contains("未指定任何 label matcher")));
    }

    /** 中文说明：高 cardinality 警告——正则 matcher 无 job/instance。 */
    @Test
    void testHighCardinalityRegexWithoutJob() {
        String expr = "http_requests_total{status=~\"5..\"}";
        PromRuleService.AnalysisResult r = service.analyze(
                "rule6", expr, PromRuleApiRequest.RuleType.ALERTING, false);
        assertTrue(r.success());
        assertTrue(r.diagnostics().stream().anyMatch(d ->
                "HIGH_CARDINALITY".equals(d.code()) && "WARNING".equals(d.severity())));
        assertTrue(r.diagnostics().stream().anyMatch(d ->
                d.message().contains("正则 matcher 但未限定 job/instance")));
    }

    /** 中文说明：高 cardinality 警告——label matcher 数量超限。 */
    @Test
    void testHighCardinalityTooManyLabels() {
        StringBuilder sb = new StringBuilder("http_requests_total{");
        sb.append("job=\"api\",");
        sb.append("instance=\"host1:9090\",");
        for (int i = 0; i < 10; i++) {
            sb.append("label").append(i).append("=\"v").append(i).append("\",");
        }
        sb.append("status=\"200\"}");
        PromRuleService.AnalysisResult r = service.analyze(
                "rule7", sb.toString(), PromRuleApiRequest.RuleType.ALERTING, false);
        assertTrue(r.success());
        assertTrue(r.diagnostics().stream().anyMatch(d ->
                "HIGH_CARDINALITY".equals(d.code()) && "WARNING".equals(d.severity())));
    }

    /** 中文说明：未知函数触发 UNSUPPORTED_SYNTAX 警告。 */
    @Test
    void testUnknownFunctionWarning() {
        String expr = "unknown_func(http_requests_total[5m])";
        PromRuleService.AnalysisResult r = service.analyze(
                "rule8", expr, PromRuleApiRequest.RuleType.ALERTING, false);
        assertTrue(r.success());
        assertTrue(r.diagnostics().stream().anyMatch(d ->
                "UNSUPPORTED_SYNTAX".equals(d.code()) && "WARNING".equals(d.severity())));
        assertTrue(r.functionWitnesses().stream().anyMatch(w ->
                "unknown_func".equals(w.functionName()) && "未知".equals(w.category())));
    }

    /** 中文说明：子查询检测——[5m:1m] 语法。 */
    @Test
    void testSubqueryDetection() {
        String expr = "rate(http_requests_total[5m:1m])";
        PromRuleService.AnalysisResult r = service.analyze(
                "rule9", expr, PromRuleApiRequest.RuleType.ALERTING, false);
        assertTrue(r.success());
        assertTrue(r.exprSummary().hasSubquery());
        assertNotNull(r.exprSummary().timeWindow());
    }

    /** 中文说明：二元操作——两个 rate 相除。 */
    @Test
    void testBinaryOperation() {
        String expr = "sum(rate(a_total[5m])) / sum(rate(b_total[5m]))";
        PromRuleService.AnalysisResult r = service.analyze(
                "rule10", expr, PromRuleApiRequest.RuleType.ALERTING, false);
        assertTrue(r.success());
        assertTrue(r.functionWitnesses().stream().anyMatch(w -> "sum".equals(w.functionName())));
        assertEquals(2, r.functionWitnesses().stream().filter(w ->
                "rate".equals(w.functionName())).count());
    }

    /** 中文说明：increase 函数识别与分类。 */
    @Test
    void testIncreaseFunction() {
        String expr = "increase(http_requests_total{job=\"api\"}[1h])";
        PromRuleService.AnalysisResult r = service.analyze(
                "rule11", expr, PromRuleApiRequest.RuleType.ALERTING, false);
        assertTrue(r.success());
        assertTrue(r.functionWitnesses().stream().anyMatch(w ->
                "increase".equals(w.functionName()) && "区间速率".equals(w.category())));
        assertEquals("1h", r.exprSummary().timeWindow());
    }

    /** 中文说明：sum_over_time 时序聚合函数识别。 */
    @Test
    void testSumOverTimeFunction() {
        String expr = "sum_over_time(http_requests_total{job=\"api\"}[1h])";
        PromRuleService.AnalysisResult r = service.analyze(
                "rule12", expr, PromRuleApiRequest.RuleType.ALERTING, false);
        assertTrue(r.success());
        assertTrue(r.functionWitnesses().stream().anyMatch(w ->
                "sum_over_time".equals(w.functionName()) && "时序聚合".equals(w.category())));
    }

    /** 中文说明：label_replace 变换函数识别。 */
    @Test
    void testLabelReplaceFunction() {
        String expr = "label_replace(up, \"host\", \"$1\", \"instance\", \"(.*):.*\")";
        PromRuleService.AnalysisResult r = service.analyze(
                "rule13", expr, PromRuleApiRequest.RuleType.ALERTING, false);
        assertTrue(r.success());
        assertTrue(r.functionWitnesses().stream().anyMatch(w ->
                "label_replace".equals(w.functionName()) && "Label 变换".equals(w.category())));
    }

    /** 中文说明：批量部分成功部分失败。 */
    @Test
    void testBatchPartialSuccess() {
        List<PromRuleApiRequest> items = List.of(
                new PromRuleApiRequest(
                        "ok1", "rate(http_requests_total[5m])",
                        PromRuleApiRequest.RuleType.ALERTING, false),
                new PromRuleApiRequest(
                        "bad", "",
                        PromRuleApiRequest.RuleType.ALERTING, false),
                new PromRuleApiRequest(
                        "ok2", "sum by (job) (up)",
                        PromRuleApiRequest.RuleType.ALERTING, false));
        PromRuleService.BatchResult br = service.analyzeBatch(items);
        assertNotNull(br.results().get(0));
        assertNull(br.results().get(1));
        assertNotNull(br.results().get(2));
        assertEquals(1, br.partialFailures().size());
        assertEquals(1, br.partialFailures().get(0).index());
        assertEquals("NULL_INPUT", br.partialFailures().get(0).errorCode());
    }

    /** 中文说明：可读摘要包含关键信息。 */
    @Test
    void testReadableSummaryContent() {
        String expr = "sum by (job) (rate(http_requests_total{job=\"api\"}[5m]))";
        PromRuleService.AnalysisResult r = service.analyze(
                "rule14", expr, PromRuleApiRequest.RuleType.ALERTING, false);
        assertTrue(r.success());
        assertNotNull(r.exprSummary().readableSummary());
        assertTrue(r.exprSummary().readableSummary().contains("sum"));
        assertTrue(r.exprSummary().readableSummary().contains("http_requests_total"));
        assertTrue(r.exprSummary().readableSummary().contains("5m"));
        assertTrue(r.exprSummary().readableSummary().contains("job"));
    }
}
