package com.devtools.mongopipe;

/**
 * MongoDB 聚合管道分析服务统一异常。
 * 错误码枚举覆盖：
 * - INVALID_JSON：pipeline 文本不是合法 JSON 数组。
 * - INVALID_STAGE_SHAPE：stage 对象结构不符合预期（非单键对象等）。
 * - MISSING_REQUIRED_FIELD：$lookup 缺 as 等必填字段（ERROR 级别，不静默通过）。
 * - SIZE_REJECTED：stage 数、单 stage 字节、批量条数超出 DOC 锁定上界。
 * - UNKNOWN_STAGE：stage 名不在 StageSupportTable 中（WARNING 级别，仅诊断记录）。
 * - DEPTH_TRUNCATED：复杂 stage 嵌套深度或字段路径深度超限截断。
 *
 * 与任务 183 NoSQL 排版的差异：
 * - 183 使用 TRAILING_COMMA / UNKNOWN_OP，本任务使用 UNKNOWN_STAGE / MISSING_REQUIRED_FIELD。
 * - 183 处理 JSON 词法，本任务处理 pipeline 语义，错误码命名空间独立。
 */
public class MongoPipeException extends RuntimeException {

    public enum ErrorCode {
        INVALID_JSON,
        INVALID_STAGE_SHAPE,
        MISSING_REQUIRED_FIELD,
        SIZE_REJECTED,
        UNKNOWN_STAGE,
        DEPTH_TRUNCATED
    }

    private final ErrorCode errorCode;
    private final String detail;

    /**
     * 中文说明：错误码与辅助明细用于 HTTP 门面与批量部分失败索引映射。
     * 字段引用未闭合的 witness 记录在响应体 diagnostics 中，不使用异常抛出。
     */
    public MongoPipeException(ErrorCode errorCode, String message, String detail) {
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
