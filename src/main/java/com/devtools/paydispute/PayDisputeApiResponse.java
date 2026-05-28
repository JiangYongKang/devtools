package com.devtools.paydispute;

import java.util.List;

/**
 * 支付争议举证材料打包响应体（单条）。
 * 字段覆盖打包清单、索引键、缺口 witness、不可达说明与版本绑定。
 * 禁止将「打包完成」与「部分缺失可提交」混为同一完成码而不带缺失列表字段。
 *
 * packageStatus 取值：
 * - FULL_PACKAGE: 全部必选材料齐全，打包完整
 * - PARTIAL_PACKAGE: 存在必选材料缺失，但 allowPartialSubmission=true 允许提交
 * - GAP_BLOCKED: 存在必选材料缺失且禁止部分提交（抛异常，不出现在正常响应）
 *
 * hasGaps=true 时 gapWitnesses 非空，明确标记缺口。
 */
public record PayDisputeApiResponse(
        String disputeId,
        String packageBatchId,
        String idempotencyKey,
        String packageStatus,
        boolean hasGaps,
        List<PackageManifestItem> packageManifest,
        String indexKey,
        String indexSummary,
        List<GapWitness> gapWitnesses,
        List<UnreachableNote> unreachableNotes,
        String ruleVersion,
        String indexVersion,
        String indexedAt,
        boolean success) {

    /**
     * 中文说明：打包清单项。
     * 按材料类型排序确定；materialHash 为 SHA-256 占位，仅校验格式不校验真实内容。
     * 相同争议、规则版本与打包批次下清单排序确定。
     */
    public record PackageManifestItem(
            String materialType,
            String materialHash,
            String materialName,
            boolean required,
            int materialIndex) {
    }

    /**
     * 中文说明：缺口 witness。
     * 标记缺失的必选材料；severity 取值 ERROR（必选缺失）。
     * 超过 MAX_GAP_WITNESSES 时按 materialType 升序截断最早条目。
     */
    public record GapWitness(
            String kind,
            String severity,
            String materialType,
            String materialName,
            String message,
            String detectedAt) {
    }

    /**
     * 中文说明：材料不可达说明。
     * 标记 materialReachable=false 的材料；用于可索引失败追踪。
     */
    public record UnreachableNote(
            String materialType,
            String materialName,
            String reason,
            String notedAt) {
    }
}

/**
 * 批量打包响应体。
 * results 与请求 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
 */
record PayDisputeBatchApiResponse(
        List<PayDisputeApiResponse> results,
        List<BatchFailure> partialFailures) {

    /**
     * 中文说明：批量失败条目。
     * index 对应请求 items 的下标；errorCode 与 PayDisputeException.ErrorCode 对齐。
     */
    public record BatchFailure(
            int index,
            String errorCode,
            String message) {
    }
}
