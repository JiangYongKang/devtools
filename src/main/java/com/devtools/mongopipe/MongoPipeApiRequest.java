package com.devtools.mongopipe;

import java.util.List;

/**
 * MongoDB 聚合管道分析 HTTP 请求体（外部门面）。
 *
 * 与任务 183 NoSQL 排版的字段语义差异：
 * - 183 使用 queryText + prettyOptions（indentSize, sortKeys）。
 * - 本任务使用 pipelineJson（JSON 数组文本）与 failOnError 开关；两包互不复写字段。
 *
 * 与任务 079 全文检索的差异：079 使用 collection + query + projection，本任务仅处理 pipeline。
 */
public record MongoPipeApiRequest(
        String pipelineId,
        String pipelineJson,
        boolean failOnError) {
}

/**
 * 批量请求体。
 * 与单条请求共用字段 pipelineJson/failOnError；批量部分失败时返回 partialFailures。
 */
record MongoPipeBatchApiRequest(
        List<MongoPipeApiRequest> items) {
}
