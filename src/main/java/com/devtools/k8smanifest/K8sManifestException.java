package com.devtools.k8smanifest;

/**
 * Kubernetes 清单校验服务统一异常。
 * 错误码枚举覆盖：
 * - INVALID_MANIFEST：清单非有效 YAML/JSON 或结构损坏（禁止静默 best-effort 修复）。
 * - DEPTH_EXCEEDED：嵌套深度超出 DOC 锁定上界。
 * - SIZE_REJECTED：资源数、字节数、批量条数超出 DOC 锁定上界。
 * - KIND_UNKNOWN：出现未支持的资源类型，禁止静默通过。
 * - SCHEMA_VALIDATION_FAILED：schema 占位校验失败。
 * - UNSUPPORTED_FIELD：出现不支持的字段策略。
 *
 * 与其他任务包的差异：
 * - 本任务错误码聚焦 Kubernetes 清单校验，无跨包复用
 * - 禁止跨包复写错误码含义
 */
public class K8sManifestException extends RuntimeException {

    public enum ErrorCode {
        INVALID_MANIFEST,
        DEPTH_EXCEEDED,
        SIZE_REJECTED,
        KIND_UNKNOWN,
        SCHEMA_VALIDATION_FAILED,
        UNSUPPORTED_FIELD
    }

    private final ErrorCode errorCode;
    private final String detail;

    /**
     * 中文说明：错误码与辅助明细用于 HTTP 门面与批量部分失败索引映射。
     * kind 未知时须记录资源索引与 kind 名称，便于发布闸门审计。
     */
    public K8sManifestException(ErrorCode errorCode, String message, String detail) {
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
