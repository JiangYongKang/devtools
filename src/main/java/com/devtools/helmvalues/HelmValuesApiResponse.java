package com.devtools.helmvalues;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Helm Values 合并 HTTP 响应体。
 * 包含合并后 YAML、冲突 witness 列表、diff 摘要与统计信息。
 *
 * 字段命名空间与其他任务包无复写：
 * - 使用 mergedValues/conflictWitnesses/diffHunks/mergeStats 字段
 * - 本任务命名空间独立
 */
public record HelmValuesApiResponse(
        @JsonProperty("mergeId") String mergeId,
        @JsonProperty("mergeRulesVersion") String mergeRulesVersion,
        @JsonProperty("mergedValues") String mergedValues,
        @JsonProperty("conflictWitnesses") List<ConflictWitness> conflictWitnesses,
        @JsonProperty("diffHunks") List<DiffHunk> diffHunks,
        @JsonProperty("mergeStats") MergeStats mergeStats,
        @JsonProperty("emptyOverlayCode") String emptyOverlayCode,
        @JsonProperty("truncatedPaths") List<String> truncatedPaths,
        @JsonProperty("success") boolean success
) {

    /**
     * 中文说明：冲突 witness（见证点）。
     * 记录类型冲突、数组冲突、深度截断等冲突信息。
     * type 枚举：TYPE_CONFLICT / ARRAY_CONFLICT / DEPTH_TRUNCATED / KEY_COUNT_TRUNCATED
     */
    public record ConflictWitness(
            @JsonProperty("type") String type,
            @JsonProperty("keyPath") String keyPath,
            @JsonProperty("baseType") String baseType,
            @JsonProperty("overlayType") String overlayType,
            @JsonProperty("message") String message
    ) {
    }

    /**
     * 中文说明：Diff Hunk 摘要。
     * 记录合并前后的差异片段，便于 PR 闸门审查。
     * operation 枚举：ADD / MODIFY / REMOVE / ARRAY_CHANGE
     */
    public record DiffHunk(
            @JsonProperty("keyPath") String keyPath,
            @JsonProperty("operation") String operation,
            @JsonProperty("oldValue") String oldValue,
            @JsonProperty("newValue") String newValue,
            @JsonProperty("arrayChangeType") String arrayChangeType
    ) {
    }

    /**
     * 中文说明：合并统计信息。
     * 包含键数统计、深度统计、冲突计数等。
     * 最坏情况键数上界：MAX_KEY_COUNT，解析阶段已拒绝超限。
     */
    public record MergeStats(
            @JsonProperty("baseKeyCount") int baseKeyCount,
            @JsonProperty("overlayKeyCount") int overlayKeyCount,
            @JsonProperty("mergedKeyCount") int mergedKeyCount,
            @JsonProperty("maxDepth") int maxDepth,
            @JsonProperty("conflictCount") int conflictCount,
            @JsonProperty("arrayMergeCount") int arrayMergeCount,
            @JsonProperty("baseBytes") int baseBytes,
            @JsonProperty("overlayBytes") int overlayBytes,
            @JsonProperty("mergedBytes") int mergedBytes
    ) {
    }
}
