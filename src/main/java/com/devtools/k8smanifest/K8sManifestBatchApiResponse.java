package com.devtools.k8smanifest;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Kubernetes 清单批量校验 HTTP 响应体。
 * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
 * 整体 success=true 当且仅当无失败项。
 */
public record K8sManifestBatchApiResponse(
        @JsonProperty("results") List<K8sManifestApiResponse> results,
        @JsonProperty("partialFailures") List<BatchFailure> partialFailures,
        @JsonProperty("success") boolean success
) {
    /**
     * 中文说明：批量失败记录。
     * 记录失败项的索引、错误码、消息。
     */
    public record BatchFailure(
            @JsonProperty("index") int index,
            @JsonProperty("errorCode") String errorCode,
            @JsonProperty("message") String message
    ) {
    }
}
