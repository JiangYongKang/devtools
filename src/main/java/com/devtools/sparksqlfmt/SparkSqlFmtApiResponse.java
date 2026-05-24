package com.devtools.sparksqlfmt;

import java.util.List;

/**
 * Spark SQL 格式化 HTTP 响应体（外部门面）。
 * 包含排版文本、CTE 链摘要、解析失败位置与深度/体量拒绝原因。
 *
 * 与任务 018/190 差异：
 * - 新增 cteChain 字段，输出 CTE 命名链与引用关系。
 * - 新增 unsupportedClauses 字段，记录 Spark 特有子句（如 LATERAL VIEW）位置。
 * - 不包含 018 的 highlights 高亮元数据或 190 的窗口函数元数据。
 */
public record SparkSqlFmtApiResponse(
        String formattedSql,
        String dialectVersion,
        int nestingDepth,
        int fragmentSizeBytes,
        List<CteSummary> cteChain,
        List<UnsupportedClause> unsupportedClauses,
        List<Diagnostic> diagnostics,
        boolean success) {

    /**
     * 中文说明：CTE 链摘要。
     * 记录每个 CTE 的名称、定义起始位置、引用的其他 CTE 名称列表。
     */
    public record CteSummary(
            String name,
            int startLine,
            int startColumn,
            List<String> referencedCtes) {
    }

    /**
     * 中文说明：不支持的 Spark 扩展子句。
     * 用于 LATERAL VIEW 等无法按标准 SQL 排版的子句警告。
     */
    public record UnsupportedClause(
            String clauseType,
            int line,
            int column,
            String message) {
    }

    /**
     * 中文说明：诊断信息。
     * 包含警告级别与消息，用于非致命问题提示。
     */
    public record Diagnostic(
            String code,
            String severity,
            String message) {
    }
}

/**
 * 批量响应体。
 * results 与请求 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
 */
record SparkSqlFmtBatchApiResponse(
        List<SparkSqlFmtApiResponse> results,
        List<BatchFailure> partialFailures) {

    /**
     * 中文说明：批量部分失败记录。
     */
    public record BatchFailure(
            int index,
            String errorCode,
            String message) {
    }
}
