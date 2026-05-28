package com.devtools.amlalert;

import java.util.List;

/**
 * 反洗钱大额交易批量扫描/登记响应 DTO。
 * results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
 * 便于合规与稽核对齐。
 */
public record AmlAlertBatchApiResponse(
        List<AmlAlertApiResponse> results,
        List<BatchFailure> partialFailures
) {

    /**
     * 中文说明：批量失败条目。
     * 可索引失败，便于对齐具体交易。
     */
    public record BatchFailure(
            int index,
            String errorCode,
            String message
    ) {
    }
}
