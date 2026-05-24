package com.devtools.sparksqlfmt;

import java.util.List;

/**
 * Spark SQL 格式化 HTTP 请求体（外部门面）。
 *
 * 与任务 018 SQL 排版、190 Flink SQL 的字段语义差异：
 * - 018 使用 dialect 支持多方言，本任务固定为 Spark SQL 方言，无 dialect 字段。
 * - 190 面向 Flink 流处理，有 tumble/hop/session 窗口相关参数，本任务不支持。
 * - 本任务新增 uppercasedInBackticks 选项，控制反引号标识符内关键字是否大写。
 */
public record SparkSqlFmtApiRequest(
        String sql,
        KeywordCase keywordCase,
        Integer indentWidth,
        CommentPolicy commentPolicy,
        Boolean uppercasedInBackticks) {

    /**
     * 中文说明：关键字大小写策略。
     * PRESERVE 保持原样，UPPER 大写，LOWER 小写。
     */
    public enum KeywordCase {
        PRESERVE,
        UPPER,
        LOWER
    }

    /**
     * 中文说明：注释保留策略。
     * KEEP 保留全部，REMOVE 移除全部，REMOVE_LINE 仅移除行注释。
     */
    public enum CommentPolicy {
        KEEP,
        REMOVE,
        REMOVE_LINE
    }
}

/**
 * 批量请求体。
 * 与单条请求共用字段；批量部分失败时返回 partialFailures。
 */
record SparkSqlFmtBatchApiRequest(
        List<SparkSqlFmtApiRequest> items) {
}
