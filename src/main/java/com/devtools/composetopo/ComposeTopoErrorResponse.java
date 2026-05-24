package com.devtools.composetopo;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Docker Compose YAML 服务依赖拓扑错误响应体。
 * 用于 HTTP 异常处理器返回结构化错误信息。
 */
public record ComposeTopoErrorResponse(
        @JsonProperty("composeId") String composeId,
        @JsonProperty("errorCode") String errorCode,
        @JsonProperty("message") String message,
        @JsonProperty("detail") String detail,
        @JsonProperty("success") boolean success
) {
    /**
     * 中文说明：从异常构建错误响应。
     * composeId 可为 null，表示请求级错误无法定位到具体 Compose。
     */
    public static ComposeTopoErrorResponse of(ComposeTopoException ex) {
        return new ComposeTopoErrorResponse(
                null,
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDetail(),
                false);
    }
}
