package com.devtools.dagsched;

import java.util.List;

/**
 * 批量 DAG 调度分析响应。
 * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
 */
public record DagSchedBatchApiResponse(
        List<DagSchedApiResponse> results,
        List<BatchFailure> partialFailures) {

    public record BatchFailure(
            int index,
            String errorCode,
            String message) {
    }
}
