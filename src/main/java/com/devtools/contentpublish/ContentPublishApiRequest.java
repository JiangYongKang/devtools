package com.devtools.contentpublish;

import java.util.List;
import java.util.Map;

/**
 * 内容发布治理请求 DTO。
 * 版本数据由调用方注入占位，不连接真实 CMS 或 CDN。
 * 版本字段用于规则版本冲突检测与快照语义绑定。
 */
public record ContentPublishApiRequest(
        String articleId,
        String baselineVersion,
        String targetVersion,
        Map<String, String> baselineFields,
        Map<String, String> targetFields,
        List<BlockItem> openBlocks,
        String idempotencyKey,
        String diffRuleVersion,
        String gateRuleVersion,
        String publishType,
        String batchId
) {

    /**
     * 中文说明：未闭合阻断项。
     * 由调用方传入，存在未闭合阻断项时禁止静默发布。
     * blockKind 须为 DOC 声明的阻断类型子集。
     */
    public record BlockItem(
            String blockId,
            String blockKind,
            String severity,
            String message,
            String fieldName,
            boolean closed
    ) {
    }

    /**
     * 中文说明：版本快照内容。
     * 快照不可变假设：一旦创建，字段值与版本标识永不修改。
     * 并发预检语义：只读快照，不做写操作。
     */
    public record VersionSnapshot(
            String versionId,
            Map<String, String> fields,
            boolean parsable,
            String parseError,
            String createdAt
    ) {
    }

    /**
     * 中文说明：批量预检请求。
     * 支持部分失败，失败项通过 partialFailures 返回索引与错误信息。
     */
    public record BatchRequest(
            List<ContentPublishApiRequest> items
    ) {
    }
}
