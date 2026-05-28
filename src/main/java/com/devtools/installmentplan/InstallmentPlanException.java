package com.devtools.installmentplan;

/**
 * 分期计划服务统一异常。
 * 错误码枚举覆盖：
 * - INVALID_REQUEST：请求格式非法（null、缺必填字段等）。
 * - FIELD_ILLEGAL：字段值非法（金额非数字、期次非正整数、orderId 超长等）。
 * - PERIOD_EXCEEDED：期次数超出 MAX_PERIODS。
 * - INTEREST_RATE_EXCEEDED：年化利率超出 MAX_ANNUAL_RATE。
 * - RULE_VERSION_MISMATCH：规则版本与当前版本不一致。
 * - AMOUNT_NOT_CLOSED：期次合计与本金不等且差额超过精度容忍。
 * - PLAN_SIZE_EXCEEDED：单计划序列化字节超出 MAX_PLAN_BYTES。
 * - BATCH_SIZE_EXCEEDED：批量条数超出 MAX_BATCH_ITEMS。
 * - GENERATION_FAILED：参数不足无法生成计划，与 PLAN_ALREADY_GENERATED 语义不重叠，
 *   禁止将「计划已生成」与「参数不足无法生成」混为同一结果码而不带原因字段。
 *
 * 与其他任务包（payvoucher/abacpolicy）的错误码命名空间独立。
 */
public class InstallmentPlanException extends RuntimeException {

    public enum ErrorCode {
        INVALID_REQUEST,
        FIELD_ILLEGAL,
        PERIOD_EXCEEDED,
        INTEREST_RATE_EXCEEDED,
        RULE_VERSION_MISMATCH,
        AMOUNT_NOT_CLOSED,
        PLAN_SIZE_EXCEEDED,
        BATCH_SIZE_EXCEEDED,
        GENERATION_FAILED
    }

    private final ErrorCode errorCode;
    private final String detail;

    /**
     * 中文说明：错误码与辅助明细用于 HTTP 门面与批量部分失败索引映射，
     * detail 作为不可生成原因字段，禁止包含敏感信息。
     */
    public InstallmentPlanException(ErrorCode errorCode, String message, String detail) {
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
