package com.devtools.esdsl;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Elasticsearch Query DSL 批量摘要 HTTP 响应体。
 * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
 *
 * 与任务 079 批量响应字段命名空间无复写：
 * - 079 使用 buildResults/buildFailures 字段
 * - 本任务使用 results/partialFailures 字段
 */
public record EsDslBatchApiResponse(
        @JsonProperty("results") List<EsDslApiResponse> results,
        @JsonProperty("partialFailures") List<BatchFailure> partialFailures
) {
    /**
     * 中文说明：批量部分失败记录。
     * 包含失败索引、错误码、错误信息，便于发布闸门快速定位问题 DSL。
     */
    public record BatchFailure(
            @JsonProperty("index") int index,
            @JsonProperty("errorCode") String errorCode,
            @JsonProperty("errorMessage") String errorMessage
    ) {
    }
}
