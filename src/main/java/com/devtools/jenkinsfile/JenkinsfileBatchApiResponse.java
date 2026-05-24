package com.devtools.jenkinsfile;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Jenkinsfile 批量解析 HTTP 响应体。
 * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
 *
 * 整体 success=true 当且仅当无失败项。
 */
public record JenkinsfileBatchApiResponse(
        @JsonProperty("results") List<JenkinsfileApiResponse> results,
        @JsonProperty("partialFailures") List<BatchFailure> partialFailures,
        @JsonProperty("success") boolean success
) {
    /**
     * 中文说明：批量部分失败记录。
     * 包含失败索引、错误码、错误信息、行号，便于发布闸门快速定位问题 Jenkinsfile。
     */
    public record BatchFailure(
            @JsonProperty("index") int index,
            @JsonProperty("errorCode") String errorCode,
            @JsonProperty("errorMessage") String errorMessage,
            @JsonProperty("lineNumber") Integer lineNumber
    ) {
    }
}
