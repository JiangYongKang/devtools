package com.devtools.promrule;

import java.util.List;

/**
 * Prometheus 告警规则解析 HTTP 请求体（外部门面）。
 *
 * 静态解析 disclaimer：本服务仅做表达式文本静态分析，不连接 Prometheus 做实时 series 采样。
 *
 * 字段语义：
 * - ruleId：调用方注入的规则标识，用于批量结果对齐
 * - exprText：PromQL 表达式文本，支持告警规则与 recording rule
 * - ruleType：规则类型，ALERTING 或 RECORDING
 * - failOnError：true 时若存在 ERROR 级别诊断则整体抛出异常
 *
 * recording rule 占位策略：NAME_AND_SUMMARY_ONLY，仅记录规则名与表达式摘要，不展开计算。
 */
public record PromRuleApiRequest(
        String ruleId,
        String exprText,
        RuleType ruleType,
        boolean failOnError) {

    public enum RuleType {
        ALERTING,
        RECORDING
    }
}

/**
 * 批量请求体。
 * 与单条请求共用字段；批量部分失败时返回 partialFailures 给出 (index, code, message)。
 */
record PromRuleBatchApiRequest(
        List<PromRuleApiRequest> items) {
}
