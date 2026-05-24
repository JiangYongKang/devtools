package com.devtools.promrule;

import java.util.List;

/**
 * Prometheus 告警规则解析响应体（单条）。
 * 字段覆盖：表达式结构化摘要、label matcher 列表、函数调用 witness、诊断信息。
 * warning 与 error 严格分离，严重级别通过 severity 字段区分，禁止混为同一输出而不带级别。
 *
 * 静态解析 disclaimer：本服务仅做表达式文本静态分析，不连接 Prometheus 做实时 series 采样。
 */
public record PromRuleApiResponse(
        String ruleId,
        String functionTableVersion,
        String summaryVersion,
        boolean exprTruncated,
        ExprSummary exprSummary,
        List<LabelMatcher> labelMatchers,
        List<FunctionWitness> functionWitnesses,
        List<Diagnostic> diagnostics,
        boolean success) {

    /**
     * 中文说明：表达式结构化摘要。
     * 包含指标名、聚合分组维度、时间窗口（若有）、子查询标记。
     * 输出顺序稳定，便于变更审计对齐。
     */
    public record ExprSummary(
            String metricName,
            List<String> aggregateBy,
            List<String> aggregateWithout,
            String timeWindow,
            boolean hasSubquery,
            String readableSummary) {
    }

    /**
     * 中文说明：Label Matcher 条目。
     * 包含标签名、匹配操作符、匹配值、是否为正则匹配。
     * 按标签名字典序稳定输出。
     */
    public record LabelMatcher(
            String labelName,
            String operator,
            String value,
            boolean isRegex) {
    }

    /**
     * 中文说明：函数调用 witness。
     * 记录函数名、分类、在表达式中的位置、是否含时间窗口。
     * 按出现顺序稳定输出。
     */
    public record FunctionWitness(
            String functionName,
            String category,
            int position,
            boolean hasTimeWindow,
            String description) {
    }

    /**
     * 中文说明：通用诊断条目。
     * code 用于与 DOC 错误体字段对齐；severity 取值 WARNING 或 ERROR。
     * 包含：HIGH_CARDINALITY、UNSUPPORTED_SYNTAX、PARSE_TRUNCATED 等。
     */
    public record Diagnostic(
            String code,
            String severity,
            int position,
            String message) {
    }
}

/**
 * 批量响应体。
 * results 与 items 等长，失败项以 null 占位；partialFailures 给出失败索引与原因。
 * 整体 success=true 当且仅当无失败项。
 */
record PromRuleBatchApiResponse(
        List<PromRuleApiResponse> results,
        List<BatchFailure> partialFailures,
        boolean success) {

    public record BatchFailure(
            int index,
            String errorCode,
            String message) {
    }
}
