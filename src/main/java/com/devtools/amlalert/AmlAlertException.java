package com.devtools.amlalert;

import lombok.Getter;

/**
 * 反洗钱大额交易识别领域异常。
 * 与 DOC 中错误码一一对应，用于区分业务失败与系统失败。
 * 禁止在异常中包含真实交易或客户标识字面。
 */
@Getter
public class AmlAlertException extends RuntimeException {

    /**
     * 中文说明：错误码枚举，与 DOC 中错误体一一对应。
     * 禁止将「已标记」与「待人工复核」混为同一错误码。
     */
    public enum ErrorCode {
        INVALID_REQUEST,
        RULE_VERSION_MISMATCH,
        MISSING_REQUIRED_FIELD,
        THRESHOLD_RULE_CONFLICT,
        DUPLICATE_MARKING,
        MISSING_REPORT_WITNESS,
        BATCH_SIZE_EXCEEDED,
        DRAFT_EXPIRED,
        FIELD_COUNT_EXCEEDED,
        CURRENCY_CONVERSION_FAILED
    }

    private final ErrorCode errorCode;
    private final String detail;
    private final Object extra;

    /**
     * 中文说明：构造异常。
     * 币种折算占位：本版本汇率固定，折算失败时抛 CURRENCY_CONVERSION_FAILED。
     * 阈值边界：等于阈值时触发达阈值标记，禁止静默不标记。
     */
    public AmlAlertException(ErrorCode errorCode, String message, String detail) {
        super(message);
        this.errorCode = errorCode;
        this.detail = detail;
        this.extra = null;
    }

    public AmlAlertException(ErrorCode errorCode, String message, String detail, Object extra) {
        super(message);
        this.errorCode = errorCode;
        this.detail = detail;
        this.extra = extra;
    }
}
