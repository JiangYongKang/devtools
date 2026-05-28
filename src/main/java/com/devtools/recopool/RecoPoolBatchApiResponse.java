package com.devtools.recopool;

import java.util.List;

/**
 * 推荐池曝光计数批量响应体。
 * results 与请求 items 等长，失败项以 null 占位。
 * partialFailures 记录 (index, errorCode, message)，便于调用方定位失败项。
 * 整体 success=true 当且仅当无失败项。
 */
public record RecoPoolBatchApiResponse(
        List<RecoPoolApiResponse> results,
        List<BatchFailure> partialFailures,
        boolean success) {

    /**
     * 中文说明：批量部分失败记录。
     * index 对应请求 items 的下标，用于可索引失败定位。
     */
    public record BatchFailure(
            int index,
            String errorCode,
            String message,
            String credibility) {
    }
}
