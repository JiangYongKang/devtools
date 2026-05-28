package com.devtools.walletlimit;

import java.util.List;

/**
 * 钱包限额频控评估响应 DTO。
 * 包含各维度剩余占位、冻结 witness、超限说明、解冻条件占位与版本绑定。
 * 「未超限」与「评估失败降级」通过 credibility 字段区分，禁止混为同一结果码。
 */
public record WalletLimitApiResponse(
        String accountId,
        String operationType,
        boolean allowed,
        boolean frozen,
        double credibility,
        List<LimitDimensionResult> dimensionResults,
        List<LimitWitness> witnesses,
        String unfreezeCondition,
        String ruleVersion,
        String algorithmVersion,
        String requestId,
        String evaluatedAt,
        boolean success
) {

    /**
     * 中文说明：单维度限额评估结果。
     * 输出剩余占位（次数/金额）与窗口信息，便于风控与客服对齐。
     */
    public record LimitDimensionResult(
            String dimension,
            long countLimit,
            long usedCount,
            long remainingCount,
            long amountLimit,
            long usedAmount,
            long remainingAmount,
            int windowSeconds,
            long windowStart,
            boolean exceeded,
            String exceedReason
    ) {
    }

    /**
     * 中文说明：超限/冻结 witness。
     * 已冻结账户必须返回阻断 witness，禁止静默放行。
     * 排序规则：严重级别降序 + 时间降序。
     */
    public record LimitWitness(
            String kind,
            String severity,
            String dimension,
            String accountId,
            String message,
            long limitValue,
            long actualValue,
            String detectedAt
    ) {
    }
}
