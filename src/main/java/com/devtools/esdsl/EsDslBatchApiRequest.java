package com.devtools.esdsl;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Elasticsearch Query DSL 批量摘要 HTTP 请求体。
 * 支持批量查询与部分失败索引，便于发布闸门对齐。
 *
 * 与任务 079 批量构造职责差异：
 * - 079：批量构造多个查询（约束树→序列化）
 * - 本任务：批量摘要多个 DSL（DSL→摘要+风险）
 * - 两者批量模式类似但方向相反，禁止跨包复写批量逻辑。
 */
public record EsDslBatchApiRequest(
        @JsonProperty("items") List<EsDslApiRequest> items
) {
}
