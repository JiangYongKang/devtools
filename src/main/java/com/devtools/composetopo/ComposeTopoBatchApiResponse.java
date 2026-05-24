package com.devtools.composetopo;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Docker Compose YAML 服务依赖拓扑批量 HTTP 响应体。
 * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
 * 整体 success=true 当且仅当无失败项。
 */
public record ComposeTopoBatchApiResponse(
        @JsonProperty("results") List<ComposeTopoApiResponse> results,
        @JsonProperty("partialFailures") List<BatchFailure> partialFailures,
        @JsonProperty("success") boolean success
) {
    /**
     * 中文说明：批量部分失败记录。
     * 包含失败项索引、错误码、错误信息，便于定位问题。
     */
    public record BatchFailure(
            @JsonProperty("index") int index,
            @JsonProperty("errorCode") String errorCode,
            @JsonProperty("message") String message
    ) {
    }
}
