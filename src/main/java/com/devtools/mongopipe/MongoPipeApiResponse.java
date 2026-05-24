package com.devtools.mongopipe;

import java.util.List;

/**
 * MongoDB 聚合管道分析响应体（单条）。
 * 字段覆盖逐 stage 摘要、字段引用未闭合 witness、重复 $match 合并建议、截断标记。
 * warning 与 error 分离，严重级别通过 severity 字段区分，禁止混为同一输出而不带级别。
 *
 * 与任务 183 NoSQL 排版的差异：
 * - 183 输出 formattedText + syntaxErrors；本任务输出 stageSummaries + referenceWitnesses。
 * - 183 处理 JSON 词法与缩进，本任务处理 pipeline 语义与字段引用，职责正交。
 */
public record MongoPipeApiResponse(
        String pipelineId,
        String stageTableVersion,
        String summaryVersion,
        int stageCount,
        int truncatedCount,
        List<StageSummary> stageSummaries,
        List<ReferenceWitness> referenceWitnesses,
        List<OrderSuggestion> orderSuggestions,
        List<Diagnostic> diagnostics,
        boolean success) {

    /**
     * 中文说明：单 stage 摘要。
     * 包含 stage 索引、名称、分类、可读摘要文本、是否截断标记。
     * 输出顺序与 pipeline 输入顺序一致，便于变更审计对齐。
     */
    public record StageSummary(
            int index,
            String stageName,
            String category,
            String summary,
            boolean truncated) {
    }

    /**
     * 中文说明：字段引用未闭合 witness。
     * 记录某 stage 引用的字段路径在之前的输出中未定义。
     * 按 (stageIndex, fieldPath) 稳定排序输出。
     */
    public record ReferenceWitness(
            int stageIndex,
            String stageName,
            String fieldPath,
            String severity,
            String message) {
    }

    /**
     * 中文说明：stage 顺序建议占位。
     * 基于 StageSupportTable.Category.order() 给出建议位置；
     * 当前仅输出重复 $match 合并建议，不做实际重排。
     */
    public record OrderSuggestion(
            String kind,
            int fromIndex,
            int suggestedAfterIndex,
            String message) {
    }

    /**
     * 中文说明：通用诊断条目。
     * code 用于与 DOC 错误体字段对齐；severity 取值 WARNING 或 ERROR。
     * 包含 UNKNOWN_STAGE、MISSING_REQUIRED_FIELD、DEPTH_TRUNCATED 等。
     */
    public record Diagnostic(
            String code,
            String severity,
            int stageIndex,
            String message) {
    }
}
