package com.devtools.mongopipe;

import java.util.List;

/**
 * MongoDB 聚合管道批量分析响应体。
 * results 与请求 items 等长，失败项以 null 占位；partialFailures 给出 (index, code, message)。
 * 整体 success=true 当且仅当无失败项。
 *
 * 与任务 183 NoSQL 排版的差异：
 * - 183 使用 partialFailureIndexes 记录索引；本任务使用 partialFailures 记录 (index, code, message)。
 * - 两包批量失败语义一致，但字段名独立，禁止跨包复写。
 */
public record MongoPipeBatchApiResponse(
        List<MongoPipeApiResponse> results,
        List<BatchFailure> partialFailures) {

    /**
     * 中文说明：批量部分失败记录。
     * 记录失败项的索引、错误码与消息；便于调用方定位与变更审计对齐。
     */
    public record BatchFailure(
            int index,
            String errorCode,
            String message) {
    }
}
