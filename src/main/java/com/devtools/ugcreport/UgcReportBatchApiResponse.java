package com.devtools.ugcreport;

import java.util.List;

/**
 * UGC 举报工单批量导入响应体。
 * 部分失败时 results 与 items 等长，失败项以 null 占位，
 * partialFailures 给出 (index, code, message)。
 * 整体 success=true 当且仅当无失败项。
 */
public record UgcReportBatchApiResponse(
        List<UgcReportApiResponse> results,
        List<BatchFailure> partialFailures,
        boolean success) {

    /**
     * 中文说明：批量部分失败条目，index 对应原始请求 items 中的位置。
     */
    public record BatchFailure(
            int index,
            String errorCode,
            String message) {
    }
}
