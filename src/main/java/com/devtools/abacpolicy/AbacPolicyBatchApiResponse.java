package com.devtools.abacpolicy;

import java.util.List;

/**
 * ABAC 策略批量响应体。
 * 与单条响应保持字段兼容；partialFailureIndexes 标记失败项。
 */
public record AbacPolicyBatchApiResponse(
        List<AbacPolicyApiResponse> results,
        List<BatchFailure> partialFailures) {

    /**
     * 中文说明：批量部分失败条目。
     * index 对应请求 items 的下标；errorCode 与 AbacPolicyException.ErrorCode 一致。
     */
    public record BatchFailure(
            int index,
            String errorCode,
            String message) {
    }
}
