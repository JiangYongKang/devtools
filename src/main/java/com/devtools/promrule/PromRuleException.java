package com.devtools.promrule;

/**
 * Prometheus 告警规则解析服务统一异常。
 * 错误码枚举覆盖：
 * - INVALID_EXPR：PromQL 表达式语法错误，无法解析。
 * - EXPR_TOO_LONG：单条 expr 字节数超出 MAX_EXPR_BYTES。
 * - SIZE_REJECTED：批量规则数、单批次总字节数超出 DOC 锁定上界。
 * - PARSE_TRUNCATED：表达式嵌套深度超限截断。
 * - UNSUPPORTED_SYNTAX：使用了函数支持表外的语法特性（WARNING 级别仅记录诊断）。
 *
 * 静态解析 disclaimer：本服务仅做表达式文本静态分析，不连接 Prometheus 做实时 series 采样。
 * warning 与 error 严格分离，严重级别通过 severity 字段区分，禁止混为同一输出而不带级别。
 */
public class PromRuleException extends RuntimeException {

    public enum ErrorCode {
        INVALID_EXPR,
        EXPR_TOO_LONG,
        SIZE_REJECTED,
        PARSE_TRUNCATED,
        UNSUPPORTED_SYNTAX,
        NULL_INPUT
    }

    private final ErrorCode errorCode;
    private final String detail;
    private final int position;

    /**
     * 中文说明：错误码与辅助明细用于 HTTP 门面与批量部分失败索引映射。
     * 高 cardinality 警告记录在响应体 diagnostics 中，不使用异常抛出。
     * position 用于 parse 失败定位，-1 表示未知位置。
     */
    public PromRuleException(ErrorCode errorCode, String message, String detail) {
        this(errorCode, message, detail, -1);
    }

    public PromRuleException(ErrorCode errorCode, String message, String detail, int position) {
        super(message);
        this.errorCode = errorCode;
        this.detail = detail;
        this.position = position;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public String getDetail() {
        return detail;
    }

    public int getPosition() {
        return position;
    }
}
