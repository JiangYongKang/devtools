package com.devtools.sqlparam;

import java.util.List;

/**
 * 批量分析 HTTP 响应体。
 * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
 * 整体 success=true 当且仅当无失败项。
 */
public record SqlParamBatchApiResponse(
        boolean success,
        String dialectVersion,
        List<SqlParamApiResponse> results,
        List<BatchFailure> partialFailures) {

    /** 批量单项失败记录。 */
    public record BatchFailure(
            int index,
            String errorCode,
            String message) {
    }
}
