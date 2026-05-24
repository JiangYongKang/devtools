package com.devtools.grafanadash;

import java.util.List;

/**
 * Grafana Dashboard 批量校验响应。
 * 职责：支持批量片段与部分失败索引，便于 CI 对齐。
 *
 * 部分失败策略：
 * - results 与 items 等长，失败项为 null
 * - partialFailures 记录 (index, errorCode, message)
 * - 整体 success=true 当且仅当无失败项
 */
public record GrafanaDashboardBatchApiResponse(
        List<GrafanaDashboardApiResponse> results,
        List<BatchFailure> partialFailures
) {

    /**
     * 中文说明：批量失败项。
     * 记录失败项的索引、错误码、错误信息。
     */
    public record BatchFailure(
            int index,
            String errorCode,
            String message
    ) {
    }
}
