package com.devtools.rediscmd;

import java.util.List;

/**
 * Redis 命令批量分析响应 DTO。
 * 支持部分失败：results 与输入 items 等长，失败项以 null 占位。
 *
 * partialFailures 记录所有失败项的 (index, errorCode, message)，便于 SRE runbook 对齐。
 */
public record RedisCmdBatchApiResponse(
        List<RedisCmdApiResponse> results,
        List<BatchFailure> partialFailures) {

    /**
     * 中文说明：批量失败记录。
     * index 对应输入 items 的位置，便于定位问题。
     */
    public record BatchFailure(
            int index,
            String errorCode,
            String message) {
    }
}
