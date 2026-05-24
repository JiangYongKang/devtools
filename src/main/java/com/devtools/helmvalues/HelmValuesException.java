package com.devtools.helmvalues;

/**
 * Helm Values 合并服务统一异常。
 * 错误码枚举覆盖：
 * - INVALID_YAML：values 非有效 YAML 或结构损坏（禁止静默 best-effort 修复）
 * - DEPTH_EXCEEDED：YAML 嵌套深度超出 DOC 锁定上界
 * - KEY_COUNT_EXCEEDED：单 values 键总数超出 DOC 锁定上界
 * - SIZE_REJECTED：values 字节数、批量对数超出 DOC 锁定上界
 * - TYPE_CONFLICT：同一键路径下 base 与 overlay 类型不匹配（禁止静默 coerce）
 * - ARRAY_CONFLICT：数组策略冲突或操作失败
 * - EMPTY_OVERLAY：overlay 为空时的显式空态标记（非错误，仅标记）
 *
 * 与其他任务包的差异：
 * - 本任务错误码聚焦 YAML 合并与冲突检测
 * - 命名空间独立，禁止跨包复写错误码含义
 */
public class HelmValuesException extends RuntimeException {

    public enum ErrorCode {
        INVALID_YAML,
        DEPTH_EXCEEDED,
        KEY_COUNT_EXCEEDED,
        SIZE_REJECTED,
        TYPE_CONFLICT,
        ARRAY_CONFLICT,
        EMPTY_OVERLAY
    }

    private final ErrorCode errorCode;
    private final String detail;
    private final String keyPath;

    /**
     * 中文说明：错误码与辅助明细用于 HTTP 门面与批量部分失败索引映射，
     * keyPath 用于定位类型冲突的键路径，便于冲突 witness 记录。
     */
    public HelmValuesException(ErrorCode errorCode, String message, String detail) {
        super(message);
        this.errorCode = errorCode;
        this.detail = detail;
        this.keyPath = null;
    }

    /**
     * 中文说明：带键路径的异常构造，用于类型冲突与数组冲突时精确定位。
     */
    public HelmValuesException(ErrorCode errorCode, String message, String detail, String keyPath) {
        super(message);
        this.errorCode = errorCode;
        this.detail = detail;
        this.keyPath = keyPath;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public String getDetail() {
        return detail;
    }

    public String getKeyPath() {
        return keyPath;
    }
}
