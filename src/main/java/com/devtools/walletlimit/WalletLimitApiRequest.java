package com.devtools.walletlimit;

import java.util.List;

/**
 * 钱包限额频控评估请求 DTO。
 * 不连接真实银行通道，操作数据由调用方注入占位。
 * 版本字段用于规则版本冲突检测。
 * 充值与提现差异：充值限额更宽松（次数/金额更高），提现更严格且触发冻结时 TTL 更长。
 */
public record WalletLimitApiRequest(
        String accountId,
        String operationType,
        long amount,
        String ruleVersion,
        List<LimitDimension> dimensions,
        String requestId
) {

    /**
     * 中文说明：限额维度。
     * dimension 须为 DOC 声明的类型子集（DEPOSIT/WITHDRAW/TRANSFER 占位）。
     * 支持按不同维度独立计数与冻结。
     */
    public record LimitDimension(
            String dimension,
            long countLimit,
            long amountLimit,
            int windowSeconds,
            int freezeTtlSeconds
    ) {
    }

    /**
     * 中文说明：批量评估请求。
     * 支持部分失败，失败项通过 partialFailures 返回索引与错误信息。
     */
    public record BatchRequest(
            List<WalletLimitApiRequest> items
    ) {
    }
}
