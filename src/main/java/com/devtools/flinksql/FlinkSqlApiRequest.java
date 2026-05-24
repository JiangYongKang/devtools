package com.devtools.flinksql;

import java.util.List;

/**
 * Flink SQL 窗口语义分析 HTTP 请求体（外部门面）。
 * 与任务 018 SQL 排版、189 Spark SQL 的字段语义差异：
 * - 018 使用 keywordCase + indentWidth + lineBreakStyle，侧重排版。
 * - 189 使用 sqlText + maxDepth + preserveComments，侧重 Spark CTE 缩进。
 * - 本任务使用 sqlText（Flink SQL 片段）；三包互不复写字段。
 */
public record FlinkSqlApiRequest(
        String sqlId,
        String sqlText) {
}

/**
 * 批量请求体。
 * 与单条请求共用字段 sqlText；批量部分失败时返回 partialFailureIndexes。
 */
record FlinkSqlBatchApiRequest(
        List<FlinkSqlApiRequest> items) {
}
