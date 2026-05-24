package com.devtools.nosqlfmt;

import java.util.List;

/**
 * NoSQL 查询 DSL 格式化 HTTP 请求体（外部门面）。
 * 与任务 019 YAML/JSON 互转、185 Mongo 聚合管道的字段语义差异：
 * - 019 使用 sourceFormat + targetFormat + preserveOrder；
 * - 185 使用 pipelineText + stageSummaryDepth；
 * - 本任务使用 queryText + indentSpaces + sortKeys + preserveArrayOrder；
 * - 三包互不复写字段。
 */
public record NoSqlFmtApiRequest(
        String queryId,
        String queryText,
        Integer indentSpaces,
        Boolean sortKeys,
        Boolean preserveArrayOrder,
        Boolean warnOnTrailingComma) {
}

/**
 * 批量请求体。
 * 与单条请求共用字段；批量部分失败时返回 partialFailures。
 */
record NoSqlFmtBatchApiRequest(
        List<NoSqlFmtApiRequest> items) {
}
