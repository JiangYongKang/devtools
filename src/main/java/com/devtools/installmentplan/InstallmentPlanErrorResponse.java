package com.devtools.installmentplan;

/**
 * 分期计划 HTTP 错误体。
 * 与 DOC_271 字段表对齐：success=false，errorCode、message、detail 三个必填字段。
 * detail 作为不可生成原因字段，与 payvoucher/abacpolicy 的错误体字段命名一致但命名空间独立。
 */
public record InstallmentPlanErrorResponse(
        boolean success,
        String errorCode,
        String message,
        String detail) {

    /**
     * 中文说明：从异常构造错误体；detail 用于调用方定位不可生成原因，禁止包含敏感信息。
     */
    public static InstallmentPlanErrorResponse of(InstallmentPlanException ex) {
        return new InstallmentPlanErrorResponse(
                false,
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDetail());
    }
}
