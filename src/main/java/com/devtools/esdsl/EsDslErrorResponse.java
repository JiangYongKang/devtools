package com.devtools.esdsl;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Elasticsearch Query DSL 摘要错误响应体。
 * HTTP 错误码与错误码的映射在 Controller 中定义。
 *
 * 与任务 079、183 错误响应字段命名空间无复写：
 * - 079 使用 errorCode/errorMessage/detail 字段
 * - 本任务使用 errorCode/message/detail 字段（字段名略有差异，避免跨包混淆）
 * - 183 使用 layoutError/warnings 字段，命名空间完全独立
 */
public record EsDslErrorResponse(
        @JsonProperty("success") boolean success,
        @JsonProperty("errorCode") String errorCode,
        @JsonProperty("message") String message,
        @JsonProperty("detail") String detail
) {
    /**
     * 中文说明：从异常构造错误响应。
     * 仅做字段搬运，不做语义变更，保持与 Service 层异常信息一致。
     */
    public static EsDslErrorResponse of(EsDslException ex) {
        return new EsDslErrorResponse(
                false,
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDetail()
        );
    }
}
