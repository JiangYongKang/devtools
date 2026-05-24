package com.devtools.cypherfmt;

import java.util.List;

/**
 * Cypher 查询格式化 HTTP 请求体（外部门面）。
 * 与任务 018 SQL 排版、087 图拓扑排序的字段语义差异：
 * - 018 使用 sqlText + keywordCase + indentWidth，无 cypherDialect。
 * - 087 使用 edges + vertices + sortMode，无查询文本字段。
 * - 本任务使用 cypherText + preserveComments + indentWidth；三包互不复写字段。
 */
public record CypherFmtApiRequest(
        String queryId,
        String cypherText,
        Boolean preserveComments,
        Integer indentWidth) {
}

/**
 * 批量请求体。
 * 与单条请求共用字段；批量部分失败时返回 partialFailures。
 */
record CypherFmtBatchApiRequest(
        List<CypherFmtApiRequest> items) {
}
