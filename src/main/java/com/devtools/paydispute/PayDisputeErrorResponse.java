package com.devtools.paydispute;

/**
 * 支付争议举证材料打包错误响应体。
 * 与 PayDisputeException.ErrorCode 一一对应；禁止包含敏感信息。
 *
 * 错误响应体字段：
 * - success: 固定为 false
 * - errorCode: 错误码枚举
 * - message: 错误摘要
 * - detail: 详细排障信息（无敏感）
 */
public record PayDisputeErrorResponse(
        boolean success,
        String errorCode,
        String message,
        String detail) {

    /**
     * 中文说明：从异常构造错误响应。
     * 禁止将敏感信息写入 detail；仅包含排障所需的非敏感上下文。
     */
    public static PayDisputeErrorResponse of(PayDisputeException ex) {
        return new PayDisputeErrorResponse(
                false,
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDetail());
    }
}
