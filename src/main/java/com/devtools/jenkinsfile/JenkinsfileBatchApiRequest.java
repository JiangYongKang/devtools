package com.devtools.jenkinsfile;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Jenkinsfile 批量解析 HTTP 请求体。
 * 支持批量查询与部分失败索引，便于发布闸门对齐。
 *
 * 批量条数上界：MAX_BATCH_ITEMS，超过直接返回 SIZE_REJECTED。
 */
public record JenkinsfileBatchApiRequest(
        @JsonProperty("items") List<JenkinsfileApiRequest> items
) {
}
