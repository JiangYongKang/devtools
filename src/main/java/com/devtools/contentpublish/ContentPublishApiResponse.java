package com.devtools.contentpublish;

import java.util.List;

/**
 * 内容发布治理响应 DTO。
 * 包含 diff 摘要、阻断 witness、可发布标记、快照版本与不可解析定位。
 * publishConclusion 与 publishSubStatus 分离，禁止将「可发布」与「有条件发布待人工确认」混为同一结论码。
 */
public record ContentPublishApiResponse(
        String articleId,
        String baselineVersion,
        String targetVersion,
        DiffSummary diffSummary,
        List<BlockWitness> blockWitnesses,
        GateConclusion gateConclusion,
        SnapshotInfo snapshotInfo,
        UnparseableLocation unparseableLocation,
        String idempotencyKey,
        String diffRuleVersion,
        String gateRuleVersion,
        String snapshotVersion,
        String retentionPolicy,
        boolean diffTruncated,
        String registeredAt,
        boolean success
) {

    /**
     * 中文说明：diff 摘要。
     * 按字段优先级排序，超过 MAX_DIFF_BYTES 时截断并标记 diffTruncated=true。
     * 回滚与正向发布差异：回滚时 changeDirection=ROLLBACK，正向发布时 changeDirection=FORWARD。
     */
    public record DiffSummary(
            int totalChangedFields,
            int addedFields,
            int modifiedFields,
            int removedFields,
            List<FieldDiff> fieldDiffs,
            String changeDirection,
            int estimatedDiffBytes
    ) {
    }

    /**
     * 中文说明：单字段 diff。
     * fieldName 须为 DOC 锁定的可 diff 字段子集。
     * valueTruncated 标记字段值是否因超长被截断。
     */
    public record FieldDiff(
            String fieldName,
            String changeType,
            String oldValue,
            String newValue,
            int priority,
            boolean valueTruncated
    ) {
    }

    /**
     * 中文说明：阻断 witness。
     * 存在未闭合阻断项时必须返回，禁止静默标记可发布。
     * 排序规则：严重级别降序 + 字段优先级升序 + 时间升序。
     */
    public record BlockWitness(
            String blockId,
            String blockKind,
            String severity,
            String fieldName,
            String message,
            boolean closed,
            String detectedAt,
            int priority
    ) {
    }

    /**
     * 中文说明：闸门结论。
     * publishConclusion 与 publishSubStatus 分离：
     * - PUBLISHABLE：可直接发布
     * - CONDITIONAL：有条件发布，需结合 subStatus 判断
     * - BLOCKED：阻断发布
     * publishSubStatus 提供子状态：
     * - DIRECT_PUBLISH：可直接发布
     * - HUMAN_REVIEW_REQUIRED：待人工确认
     * - BLOCKED_BY_UNCLOSED_BLOCKS：未闭合阻断项
     * - BLOCKED_BY_PARSE_ERROR：解析失败
     * - BLOCKED_BY_VERSION_SPAN：版本跨度超限
     * 禁止将「可发布」与「有条件发布待人工确认」混为同一结论码。
     */
    public record GateConclusion(
            String publishConclusion,
            String publishSubStatus,
            boolean publishable,
            boolean requiresHumanReview,
            int blockCount,
            int closedBlockCount,
            int unclosedBlockCount
    ) {
    }

    /**
     * 中文说明：快照信息。
     * 快照不可变假设：snapshotId 与 snapshotContent 一旦登记永不修改。
     * 幂等键：articleId + "|" + baselineVersion + "|" + targetVersion + "|" + snapshotVersion。
     */
    public record SnapshotInfo(
            String snapshotId,
            String baselineSnapshotHash,
            String targetSnapshotHash,
            String snapshotVersion,
            boolean immutable
    ) {
    }

    /**
     * 中文说明：不可解析版本定位。
     * 版本不可解析时返回，标记哪一侧版本解析失败及原因。
     * 可索引失败：通过 index 字段定位批量中失败项。
     */
    public record UnparseableLocation(
            boolean baselineUnparseable,
            boolean targetUnparseable,
            String baselineParseError,
            String targetParseError,
            Integer batchIndex
    ) {
    }
}
