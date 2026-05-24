package com.devtools.helmvalues;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Helm Values 批量合并 HTTP 响应体。
 * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
 * 整体 success=true 当且仅当无失败项。
 */
public record HelmValuesBatchApiResponse(
        @JsonProperty("results") List<HelmValuesApiResponse> results,
        @JsonProperty("partialFailures") List<BatchFailure> partialFailures,
        @JsonProperty("success") boolean success
) {

    /**
     * 中文说明：批量失败记录。
     * 包含失败索引、错误码与错误消息，便于 PR 闸门定位哪一对 values 合并失败。
     */
    public record BatchFailure(
            @JsonProperty("index") int index,
            @JsonProperty("errorCode") String errorCode,
            @JsonProperty("keyPath") String keyPath,
            @JsonProperty("message") String message
    ) {
    }
}
