package com.devtools.gqlbind;

import java.util.List;

/**
 * GraphQL 变量绑定检查批量响应体。
 * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
 * 整体 success=true 当且仅当无失败项。
 */
public record GqlBindBatchApiResponse(
        List<GqlBindApiResponse> results,
        List<BatchFailure> partialFailures,
        boolean success) {

    /**
     * 中文说明：批量部分失败记录。
     * index 对应请求 items 中的位置，便于 CI 闸门定位失败文档。
     */
    public record BatchFailure(
            int index,
            String errorCode,
            String message) {
    }
}
