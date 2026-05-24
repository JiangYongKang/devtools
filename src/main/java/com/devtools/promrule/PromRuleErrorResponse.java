package com.devtools.promrule;

/**
 * Prometheus 规则解析错误响应体。
 * 与 Controller 异常处理映射，字段与 DOC 错误体说明对齐。
 *
 * 静态解析 disclaimer：本服务仅做表达式文本静态分析，不连接 Prometheus 做实时 series 采样。
 */
public record PromRuleErrorResponse(
        String errorCode,
        String message,
        String detail,
        int position,
        String functionTableVersion,
        String summaryVersion) {

    public static PromRuleErrorResponse of(PromRuleException ex) {
        return new PromRuleErrorResponse(
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDetail(),
                ex.getPosition(),
                PromRuleLimits.FUNCTION_TABLE_VERSION,
                PromRuleLimits.SUMMARY_VERSION);
    }
}
