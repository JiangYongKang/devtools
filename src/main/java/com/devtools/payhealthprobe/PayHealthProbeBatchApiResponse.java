package com.devtools.payhealthprobe;

import java.util.List;

/**
 * 支付渠道健康探针批量聚合响应 DTO。
 * 支持部分失败，results 与请求 items 等长，失败项以 null 占位。
 * partialFailures 给出 (index, errorCode, message) 便于值班与发布闸门对齐。
 */
public record PayHealthProbeBatchApiResponse(
        List<PayHealthProbeApiResponse> results,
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
