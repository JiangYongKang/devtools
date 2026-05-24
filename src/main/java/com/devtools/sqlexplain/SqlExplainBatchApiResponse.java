package com.devtools.sqlexplain;

import java.util.List;

/**
 * SQL 执行计划批量分析响应。
 * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
 */
public record SqlExplainBatchApiResponse(
        List<SqlExplainApiResponse> results,
        List<BatchFailure> partialFailures) {

    public record BatchFailure(
            int index,
            String errorCode,
            String errorMessage) {
    }
}
