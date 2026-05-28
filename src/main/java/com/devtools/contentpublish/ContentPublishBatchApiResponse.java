package com.devtools.contentpublish;

import java.util.List;

/**
 * 内容发布治理批量预检响应 DTO。
 * 支持部分失败，results 与请求 items 等长，失败项以 null 占位。
 * partialFailures 给出 (index, errorCode, message) 便于编辑与 on-call 对齐。
 */
public record ContentPublishBatchApiResponse(
        List<ContentPublishApiResponse> results,
        List<BatchFailure> partialFailures
) {

    /**
     * 中文说明：批量部分失败条目。
     * index 对应请求 items 的位置，可索引定位失败项。
     */
    public record BatchFailure(
            int index,
            String errorCode,
            String message
    ) {
    }
}
