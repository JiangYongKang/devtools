package com.devtools.paydispute;

import java.util.List;

/**
 * 支付争议举证材料打包 HTTP 请求体（单条）。
 * 字段覆盖争议标识、材料清单、打包批次、幂等键与规则版本。
 *
 * 与其他任务包的字段语义差异：
 * - 本任务专注材料清单打包与缺口 witness，不读取其他任务包内字段。
 * - 材料类型子集由 DOC 锁定，运行时不可变。
 */
public record PayDisputeApiRequest(
        String disputeId,
        List<MaterialItem> materials,
        String packageBatchId,
        String idempotencyKey,
        String ruleVersion,
        boolean allowPartialSubmission) {

    /**
     * 中文说明：单项材料元数据。
     * materialType 必须在 DOC 锁定的材料类型子集内；materialHash 为 SHA-256 占位。
     * materialReachable 标记材料是否可达（占位），为 false 时触发 MATERIAL_UNREACHABLE witness。
     */
    public record MaterialItem(
            String materialType,
            String materialHash,
            String materialName,
            String materialDesc,
            boolean required,
            boolean materialReachable) {
    }
}

/**
 * 批量打包请求体。
 * 与单条请求共用字段；批量部分失败时返回 partialFailures。
 */
record PayDisputeBatchApiRequest(
        List<PayDisputeApiRequest> items) {
}
