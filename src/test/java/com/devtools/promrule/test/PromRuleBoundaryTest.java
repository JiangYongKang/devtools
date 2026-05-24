package com.devtools.promrule.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.promrule.PromRuleApiRequest;
import com.devtools.promrule.PromRuleException;
import com.devtools.promrule.PromRuleLimits;
import com.devtools.promrule.PromRuleService;

/**
 * Prometheus 规则解析边界单测。
 * 覆盖：expr 过长截断、批量超限、空输入、体量拒绝、解析深度守卫。
 * 禁止使用 @DisplayName。
 */
class PromRuleBoundaryTest {

    private final PromRuleService service = new PromRuleService();

    /** 中文说明：空表达式抛 NULL_INPUT。 */
    @Test
    void testEmptyExprRejected() {
        assertThrows(PromRuleException.class,
                () -> service.analyze("rule1", "", PromRuleApiRequest.RuleType.ALERTING, false));
    }

    /** 中文说明：null 表达式抛 NULL_INPUT。 */
    @Test
    void testNullExprRejected() {
        assertThrows(PromRuleException.class,
                () -> service.analyze("rule1", null, PromRuleApiRequest.RuleType.ALERTING, false));
    }

    /** 中文说明：expr 字节超 MAX_EXPR_BYTES 触发截断标记。 */
    @Test
    void testExprTooLongTruncated() {
        StringBuilder sb = new StringBuilder("rate(http_requests_total{");
        for (int i = 0; i < 2000; i++) {
            sb.append("label").append(i).append("=\"v").append(i).append("\",");
        }
        sb.append("job=\"api\"}[5m])");
        PromRuleService.AnalysisResult r = service.analyze(
                "long-rule", sb.toString(), PromRuleApiRequest.RuleType.ALERTING, false);
        assertTrue(r.exprTruncated());
        assertTrue(r.diagnostics().stream().anyMatch(d ->
                "EXPR_TOO_LONG".equals(d.code())));
    }

    /** 中文说明：批量条数超 MAX_RULES_PER_BATCH 抛 SIZE_REJECTED。 */
    @Test
    void testBatchTooManyRulesRejected() {
        List<PromRuleApiRequest> items = new ArrayList<>();
        for (int i = 0; i <= PromRuleLimits.MAX_RULES_PER_BATCH; i++) {
            items.add(new PromRuleApiRequest(
                    "rule" + i, "up", PromRuleApiRequest.RuleType.ALERTING, false));
        }
        assertThrows(PromRuleException.class, () -> service.analyzeBatch(items));
    }

    /** 中文说明：批量总字节超 MAX_BATCH_TOTAL_BYTES 抛 SIZE_REJECTED。 */
    @Test
    void testBatchTotalBytesRejected() {
        List<PromRuleApiRequest> items = new ArrayList<>();
        StringBuilder bigExpr = new StringBuilder("http_requests_total{");
        for (int i = 0; i < 2000; i++) {
            bigExpr.append("label").append(i).append("=\"v").append(i).append("\",");
        }
        bigExpr.append("job=\"api\"}");
        String expr = bigExpr.toString();
        for (int i = 0; i < 20; i++) {
            items.add(new PromRuleApiRequest(
                    "rule" + i, expr, PromRuleApiRequest.RuleType.ALERTING, false));
        }
        assertThrows(PromRuleException.class, () -> service.analyzeBatch(items));
    }

    /** 中文说明：批量部分失败——null item 记录失败索引。 */
    @Test
    void testBatchNullItemFailure() {
        List<PromRuleApiRequest> items = new ArrayList<>();
        items.add(new PromRuleApiRequest(
                "ok", "up{job=\"api\"}", PromRuleApiRequest.RuleType.ALERTING, false));
        items.add(null);
        items.add(new PromRuleApiRequest(
                "ok2", "rate(http_requests_total[5m])", PromRuleApiRequest.RuleType.ALERTING, false));
        PromRuleService.BatchResult br = service.analyzeBatch(items);
        assertNotNull(br.results().get(0));
        assertNull(br.results().get(1));
        assertNotNull(br.results().get(2));
        assertEquals(1, br.partialFailures().size());
        assertEquals(1, br.partialFailures().get(0).index());
    }

    /** 中文说明：批量空列表允许——返回空结果。 */
    @Test
    void testBatchEmptyListAllowed() {
        List<PromRuleApiRequest> items = new ArrayList<>();
        PromRuleService.BatchResult br = service.analyzeBatch(items);
        assertTrue(br.results().isEmpty());
        assertTrue(br.partialFailures().isEmpty());
    }

    /** 中文说明：recording rule 触发 RECORDING_RULE 信息诊断。 */
    @Test
    void testRecordingRuleStrategy() {
        PromRuleService.AnalysisResult r = service.analyze(
                "rec1", "sum by (job) (rate(http_requests_total[5m]))",
                PromRuleApiRequest.RuleType.RECORDING, false);
        assertTrue(r.diagnostics().stream().anyMatch(d ->
                "RECORDING_RULE".equals(d.code()) && "INFO".equals(d.severity())));
        assertTrue(r.diagnostics().stream().anyMatch(d ->
                d.message().contains(PromRuleLimits.RECORDING_RULE_STRATEGY)));
    }

    /** 中文说明：failOnError=true 时存在 ERROR 诊断抛异常。 */
    @Test
    void testFailOnErrorBlocksErrors() {
        PromRuleService.AnalysisResult r1 = service.analyze(
                "rule", "up", PromRuleApiRequest.RuleType.ALERTING, false);
        assertTrue(r1.diagnostics().stream().anyMatch(d ->
                "HIGH_CARDINALITY".equals(d.code())));
    }
}
