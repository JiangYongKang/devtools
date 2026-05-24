package com.devtools.cypherfmt;

import java.util.List;

/**
 * Cypher 查询格式化响应体（单条）。
 * 字段覆盖排版后文本、子句边界摘要、参数摘要、诊断列表。
 * warning 与 error 分离，严重级别通过 severity 字段区分。
 */
public record CypherFmtApiResponse(
        String queryId,
        String dialectVersion,
        String formattedText,
        List<ClauseBoundary> clauseBoundaries,
        List<ParamSummary> paramSummaries,
        List<Diagnostic> diagnostics,
        int maxNestingDepth,
        boolean success) {

    /**
     * 中文说明：子句边界摘要。
     * clause 为子句关键字（MATCH、WHERE、RETURN 等）；
     * startOffset/endOffset 为 0-based 字符偏移，用于前端定位高亮。
     */
    public record ClauseBoundary(
            String clause,
            int startOffset,
            int endOffset,
            int indentLevel) {
    }

    /**
     * 中文说明：参数占位摘要。
     * originalName 为原始参数名；maskedName 为掩码后显示名；
     * positions 为参数在原始查询中出现的所有偏移位置。
     */
    public record ParamSummary(
            String originalName,
            String maskedName,
            List<Integer> positions,
            int occurrenceCount) {
    }

    /**
     * 中文说明：通用诊断条目。
     * code 用于与 DOC 错误体字段对齐；severity 取值 WARNING 或 ERROR。
     * position 为 0-based 字符偏移，-1 表示位置未知。
     */
    public record Diagnostic(
            String code,
            String severity,
            String message,
            int position) {
    }
}

/**
 * 批量响应体。
 * results 与请求 items 等长，失败项以 null 占位；
 * partialFailures 记录失败索引与原因。
 */
record CypherFmtBatchApiResponse(
        List<CypherFmtApiResponse> results,
        List<BatchFailure> partialFailures) {

    /**
     * 中文说明：批量部分失败条目。
     * index 为请求 items 中的 0-based 索引。
     */
    public record BatchFailure(
            int index,
            String errorCode,
            String message,
            int position) {
    }
}

/**
 * 错误响应体（单条失败时 HTTP 非 200 状态码返回）。
 */
record CypherFmtErrorResponse(
        boolean success,
        String errorCode,
        String message,
        String detail,
        int position) {

    static CypherFmtErrorResponse of(CypherFmtException ex) {
        return new CypherFmtErrorResponse(
                false,
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDetail(),
                ex.getPosition());
    }
}
