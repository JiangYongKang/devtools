package com.devtools.ansiblepb;

/**
 * Ansible Playbook 摘要异常。
 * 所有异常均携带 ErrorCode，用于 HTTP 状态码映射与错误体输出。
 * 禁止对 YAML 语法错误静默跳过 play 而不给 parse 失败码。
 */
public class AnsiblePbException extends RuntimeException {

    private final ErrorCode errorCode;
    private final String detail;

    public AnsiblePbException(ErrorCode errorCode, String message, String detail) {
        super(message);
        this.errorCode = errorCode;
        this.detail = detail;
    }

    public AnsiblePbException(ErrorCode errorCode, String message, String detail, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.detail = detail;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public String getDetail() {
        return detail;
    }

    /**
     * 中文说明：错误码枚举。
     * 每个错误码对应 HTTP 状态码与错误体输出。
     * INCLUDE_LOOP 与 PARSE_FAILED 为审计关键错误，禁止静默通过。
     */
    public enum ErrorCode {
        INVALID_YAML,
        PARSE_FAILED,
        SIZE_REJECTED,
        INCLUDE_LOOP,
        INCLUDE_DEPTH_EXCEEDED,
        TOO_MANY_PLAYS,
        TOO_MANY_TASKS,
        MISSING_REQUIRED_FIELD,
        BATCH_TOO_LARGE
    }
}
