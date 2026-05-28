package com.devtools.payhealthprobe;

/**
 * 支付渠道健康探针错误响应 DTO。
 * 与异常一一对应，包含 success=false、errorCode、message、detail。
 * 全探针失效、窗口不足等场景须返回附加数据字段。
 */
public record PayHealthProbeErrorResponse(
        boolean success,
        String errorCode,
        String message,
        String detail,
        ErrorExtra extra
) {

    /**
     * 中文说明：从异常构造错误响应。
     * 无附加数据时 extra 为 null。
     */
    public static PayHealthProbeErrorResponse of(PayHealthProbeException ex) {
        return new PayHealthProbeErrorResponse(
                false,
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDetail(),
                null
        );
    }

    /**
     * 中文说明：错误附加数据。
     * 用于全探针失效时返回 witness、窗口不足时返回 completionRatio 等。
     */
    public record ErrorExtra(
            Double completionRatio,
            String expectedVersion,
            String actualVersion,
            Integer truncatedCount,
            String truncatedKind
    ) {
    }
}
