package com.devtools.ghactions;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * GitHub Actions Workflow 批量摘要 HTTP 响应体。
 * 支持部分失败索引，便于安全与合规 review 对齐。
 *
 * 静态图 disclaimer：所有分析基于静态 YAML 解析，不代表运行时真值。
 */
public record GhActionsBatchApiResponse(
        @JsonProperty("results") List<GhActionsApiResponse> results,
        @JsonProperty("partialFailures") List<BatchFailure> partialFailures,
        @JsonProperty("success") boolean success
) {
    /**
     * 中文说明：批量失败项。
     * 记录索引、错误码与消息，便于 review 对齐。
     */
    public record BatchFailure(
            @JsonProperty("index") int index,
            @JsonProperty("errorCode") String errorCode,
            @JsonProperty("message") String message
    ) {
    }
}
