package com.devtools.esdsl;

/**
 * Elasticsearch Query DSL 摘要服务统一异常。
 * 错误码枚举覆盖：
 * - INVALID_JSON：DSL 非有效 JSON 或结构损坏（禁止静默 best-effort 修复）。
 * - DEPTH_EXCEEDED：DSL 嵌套深度超出 DOC 锁定上界。
 * - SIZE_REJECTED：DSL 字节数、aggs 数、批量条数超出 DOC 锁定上界。
 * - SCRIPT_BLOCKED：调用方 failOnScript=true 且检测到 script 字段（高危标记）。
 * - UNSUPPORTED_CONSTRUCT：出现 DSL 子集外的构造（但仍会尽力生成摘要）。
 *
 * 与任务 079 全文检索构造助手、183 NoSQL 排版的差异：
 * - 079 错误码聚焦约束树构造与序列化，本任务聚焦 DSL 解析与风险检测，无复用。
 * - 183 错误码聚焦文档排版，本任务命名空间独立。
 * - 三包禁止跨包复写错误码含义。
 */
public class EsDslException extends RuntimeException {

    public enum ErrorCode {
        INVALID_JSON,
        DEPTH_EXCEEDED,
        SIZE_REJECTED,
        SCRIPT_BLOCKED,
        UNSUPPORTED_CONSTRUCT
    }

    private final ErrorCode errorCode;
    private final String detail;

    /**
     * 中文说明：错误码与辅助明细用于 HTTP 门面与批量部分失败索引映射，
     * script 检测是否静默仅在 Service 注释中说明，此处仅承载语义载体。
     */
    public EsDslException(ErrorCode errorCode, String message, String detail) {
        super(message);
        this.errorCode = errorCode;
        this.detail = detail;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public String getDetail() {
        return detail;
    }
}
