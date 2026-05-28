package com.devtools.installmentplan;

import java.util.List;

/**
 * 分期计划批量响应体。
 * 与单条响应保持字段兼容；partialFailures 标记失败项并给出不可生成原因。
 */
public record InstallmentPlanBatchApiResponse(
        List<InstallmentPlanApiResponse> results,
        List<BatchFailure> partialFailures) {

    /**
     * 中文说明：批量部分失败条目。
     * index 对应请求 items 的下标；errorCode 与 InstallmentPlanException.ErrorCode 一致；
     * message 为不可生成原因摘要，禁止包含敏感信息。
     */
    public record BatchFailure(
            int index,
            String errorCode,
            String message) {
    }
}
