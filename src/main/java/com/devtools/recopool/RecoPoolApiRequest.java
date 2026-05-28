package com.devtools.recopool;

import java.util.List;

/**
 * 推荐池曝光计数请求体。
 * 去重维度子集由 poolId + dedupKey 确定，用于算法与运营对齐。
 * ruleVersion 字段用于版本绑定，确保规则变更时可追溯。
 */
public record RecoPoolApiRequest(
        String poolId,
        String dedupKey,
        String userPlaceholder,
        String ruleVersion,
        boolean incrementExposure) {

    /**
     * 中文说明：批量请求包装。
     * items 列表与响应 results 一一对应，失败项以 null 占位。
     */
    public record BatchRequest(List<RecoPoolApiRequest> items) {
    }
}
