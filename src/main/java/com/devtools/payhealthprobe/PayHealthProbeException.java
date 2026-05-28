package com.devtools.payhealthprobe;

/**
 * 支付渠道健康探针领域异常。
 * 所有错误场景通过本异常统一抛出，Controller 负责映射为 HTTP 状态码与错误体。
 */
public class PayHealthProbeException extends RuntimeException {

    private final ErrorCode errorCode;
    private final String detail;

    public PayHealthProbeException(ErrorCode errorCode, String message, String detail) {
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

    /**
     * 中文说明：错误码枚举，与 DOC 中错误体一一对应。
     * - ALL_PROBES_FAILED：全探针失效，须返回失效 witness
     * - WINDOW_INSUFFICIENT：窗口样本不足，带 completionRatio
     * - RULE_VERSION_MISMATCH：规则版本冲突
     * - AGGREGATION_TRUNCATED：聚合结果截断（探针/渠道/witness超限）
     * - BATCH_SIZE_EXCEEDED：批量条数超限
     * - INVALID_REQUEST：请求格式非法
     * - THRESHOLD_BREACHED：阈值越界（单测边界场景）
     */
    public enum ErrorCode {
        ALL_PROBES_FAILED,
        WINDOW_INSUFFICIENT,
        RULE_VERSION_MISMATCH,
        AGGREGATION_TRUNCATED,
        BATCH_SIZE_EXCEEDED,
        INVALID_REQUEST,
        THRESHOLD_BREACHED
    }
}
