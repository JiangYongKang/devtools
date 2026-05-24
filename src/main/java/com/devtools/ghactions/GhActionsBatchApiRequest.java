package com.devtools.ghactions;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * GitHub Actions Workflow 批量摘要 HTTP 请求体。
 * 支持批量 workflow 分析与部分失败索引，便于安全与合规 review 对齐。
 *
 * 静态图 disclaimer：所有分析基于静态 YAML 解析，不代表运行时真值。
 * 并发批量解析：只读输入，不做持久化，不做写操作，线程安全。
 */
public record GhActionsBatchApiRequest(
        @JsonProperty("items") List<GhActionsApiRequest> items
) {
}
