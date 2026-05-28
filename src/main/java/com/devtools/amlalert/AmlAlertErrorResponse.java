package com.devtools.amlalert;

/**
 * 反洗钱大额交易识别错误响应 DTO。
 * 与 AmlAlertException 一一对应，禁止暴露内部实现细节。
 */
public record AmlAlertErrorResponse(
        boolean success,
        String errorCode,
        String message,
        String detail,
        Object extra
) {

    /**
     * 中文说明：从异常构造错误响应。
     * 单源转换逻辑，禁止在适配层复制。
     */
    public static AmlAlertErrorResponse of(AmlAlertException ex) {
        return new AmlAlertErrorResponse(
                false,
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDetail(),
                ex.getExtra()
        );
    }
}
