package com.devtools.ghactions;

/**
 * GitHub Actions Workflow 摘要服务统一异常。
 * 错误码枚举覆盖：
 * - INVALID_YAML：Workflow 非有效 YAML 或结构损坏（禁止静默 best-effort 修复）。
 * - SIZE_REJECTED：Workflow 字节数、job 数、批量条数超出 DOC 锁定上界。
 * - NEEDS_CYCLE：检测到 needs 循环依赖（环 witness 已记录）。
 * - UNKNOWN_JOB_REF：检测到引用不存在的 job id。
 * - JOBS_EXCEEDED：job 总数超出 MAX_JOBS 上界。
 *
 * 静态图 disclaimer：所有错误基于静态 YAML 解析，不代表运行时真值。
 */
public class GhActionsException extends RuntimeException {

    public enum ErrorCode {
        INVALID_YAML,
        SIZE_REJECTED,
        NEEDS_CYCLE,
        UNKNOWN_JOB_REF,
        JOBS_EXCEEDED
    }

    private final ErrorCode errorCode;
    private final String detail;

    /**
     * 中文说明：错误码与辅助明细用于 HTTP 门面与批量部分失败索引映射。
     * 环检测 witness 列表在响应体中提供，此处仅承载错误语义载体。
     */
    public GhActionsException(ErrorCode errorCode, String message, String detail) {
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
