package com.devtools.ghactions;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * GitHub Actions Workflow 摘要错误响应体。
 * HTTP 错误码与错误码的映射在 Controller 中定义。
 *
 * 静态图 disclaimer：错误基于静态 YAML 解析，不代表运行时真值。
 */
public record GhActionsErrorResponse(
        @JsonProperty("success") boolean success,
        @JsonProperty("errorCode") String errorCode,
        @JsonProperty("message") String message,
        @JsonProperty("detail") String detail
) {
    /**
     * 中文说明：从异常构造错误响应。
     * 仅做字段搬运，不做语义变更，保持与 Service 层异常信息一致。
     */
    public static GhActionsErrorResponse of(GhActionsException ex) {
        return new GhActionsErrorResponse(
                false,
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDetail()
        );
    }
}
