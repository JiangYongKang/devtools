package com.devtools.abacpolicy;

/**
 * ABAC 策略静态分析服务统一异常。
 * 错误码枚举覆盖：
 * - INVALID_FORMAT：策略文本与方言子集不符（结构、标识符、操作符、嵌套等）。
 * - UNKNOWN_ATTRIBUTE：条件引用未在属性类型表中登记的 attribute。
 * - TYPE_MISMATCH：条件值与属性类型表推断不符（仅 STRING 与 NUMERIC 两大类区分）。
 * - SIZE_REJECTED：规则数、条件节点数、批量条数超出 DOC 锁定上界。
 * - CONFLICT_BLOCKED：调用方 failOnConflict=true 且存在不可合并的互斥冲突（error 级别）。
 * - UNSUPPORTED_CONSTRUCT：出现方言子集不支持的构造（嵌套 NOT、通配符、正则子句等）。
 *
 * 与任务 135 RBAC 矩阵、137 OAuth2 scope 的差异：
 * - 135 仅处理 (role, permission) 对，错误码无 TYPE_MISMATCH/CONFLICT_BLOCKED。
 * - 137 仅处理 scope 字符串，错误码无 UNSUPPORTED_CONSTRUCT。
 * - 三包禁止跨包复写错误码含义，本类命名空间独立。
 */
public class AbacPolicyException extends RuntimeException {

    public enum ErrorCode {
        INVALID_FORMAT,
        UNKNOWN_ATTRIBUTE,
        TYPE_MISMATCH,
        SIZE_REJECTED,
        CONFLICT_BLOCKED,
        UNSUPPORTED_CONSTRUCT
    }

    private final ErrorCode errorCode;
    private final String detail;

    /**
     * 中文说明：错误码与辅助明细用于 HTTP 门面与批量部分失败索引映射，
     * 冲突检测是否完备在 Service 注释中说明，此处仅承载语义载体。
     */
    public AbacPolicyException(ErrorCode errorCode, String message, String detail) {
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
