package com.devtools.ugcreport;

import lombok.Getter;

/**
 * UGC 举报工单统一异常。
 * 错误码枚举覆盖：
 * - INVALID_FORMAT：请求格式非法（null、缺必填字段等）。
 * - EVIDENCE_MISSING：证据字段缺失或为空；可索引失败时在批量结果中标记 index。
 * - DUPLICATE_REPORT：相同举报（同举报人+同目标内容+同举报类型）重复提交。
 * - ILLEGAL_TRANSITION：阶段迁移不符合 DOC 锁定迁移表；生成非法跃迁 witness。
 * - SLA_TIMEOUT_BLOCKED：SLA 已超时工单禁止执行非超时 witness 相关操作。
 * - SIZE_EXCEEDED：证据条数、批量条数等超出 DOC 锁定上界。
 * - RULE_VERSION_MISMATCH：规则版本与服务端不一致。
 *
 * 与其他任务包的错误码命名空间独立，禁止跨包复写。
 */
@Getter
public class UgcReportException extends RuntimeException {

    public enum ErrorCode {
        INVALID_FORMAT,
        EVIDENCE_MISSING,
        DUPLICATE_REPORT,
        ILLEGAL_TRANSITION,
        SLA_TIMEOUT_BLOCKED,
        SIZE_EXCEEDED,
        RULE_VERSION_MISMATCH
    }

    private final ErrorCode errorCode;
    private final String detail;

    /**
     * 中文说明：错误码与辅助明细用于 HTTP 门面与批量部分失败索引映射，
     * 非法跃迁与 SLA 超时的详细语义在 Service 注释中说明，此处仅承载语义载体。
     */
    public UgcReportException(ErrorCode errorCode, String message, String detail) {
        super(message);
        this.errorCode = errorCode;
        this.detail = detail;
    }
}
