package com.devtools.topicpage;

import java.util.List;

/**
 * 批量编排预检响应体。
 * results 与请求 items 等长，失败项以 null 占位；
 * partialFailures 给出 (index, errorCode, message) 可索引失败。
 */
public record TopicPageBatchApiResponse(
        List<TopicPageApiResponse> results,
        List<BatchFailure> partialFailures) {

    /**
     * 中文说明：批量部分失败条目。
     * index：请求 items 中的索引；
     * errorCode：TopicPageException.ErrorCode 枚举名；
     * message：错误摘要。
     */
    public record BatchFailure(
            int index,
            String errorCode,
            String message) {
    }
}
