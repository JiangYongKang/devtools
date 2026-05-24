package com.devtools.sqlparam;

import java.util.List;

/**
 * SQL 参数化识别 HTTP 响应体（单条）。
 * 字段顺序稳定，便于安全扫描与发布闸门做固定字段匹配。
 * 与任务 018 SQL 排版职责差异：本任务返回占位/字面量分析结果，不返回格式化 SQL。
 */
public record SqlParamApiResponse(
        String dialectVersion,
        String escapeRuleVersion,
        boolean success,
        int whereClauseCount,
        int totalLiteralCount,
        int totalPlaceholderCount,
        List<WhereClauseResult> whereClauses,
        List<Warning> warnings,
        String confidence) {

    /** WHERE 子句分析结果。索引在原 SQL 中的位置（0-based 字节偏移）。 */
    public record WhereClauseResult(
            int clauseIndex,
            int startOffset,
            int endOffset,
            List<PlaceholderInfo> placeholders,
            List<LiteralInfo> literals,
            List<DuplicateWitness> duplicates) {
    }

    /** 占位符信息。 */
    public record PlaceholderInfo(
            int index,
            int startOffset,
            String style,
            String name,
            boolean dialectMismatch) {
    }

    /** 字面量信息（掩码后）。 */
    public record LiteralInfo(
            int index,
            int startOffset,
            int endOffset,
            String literalType,
            String maskedValue,
            int length) {
    }

    /** 重复字面量 witness。 */
    public record DuplicateWitness(
            String literalType,
            String maskedValue,
            int occurrenceCount,
            List<Integer> indexes) {
    }

    /** 警告信息。 */
    public record Warning(
            String code,
            String severity,
            String message,
            Integer startOffset) {
    }
}
