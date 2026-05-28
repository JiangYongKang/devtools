package com.devtools.walletlimit;

/**
 * 钱包限额频控错误响应 DTO。
 * 与异常一一对应，包含 success=false、errorCode、message、detail。
 * 超限阻断、已冻结、维度缺失等场景须返回附加数据字段。
 */
public record WalletLimitErrorResponse(
        boolean success,
        String errorCode,
        String message,
        String detail,
        ErrorExtra extra
) {

    /**
     * 中文说明：从异常构造错误响应。
     * 无附加数据时 extra 为 null。
     */
    public static WalletLimitErrorResponse of(WalletLimitException ex) {
        return new WalletLimitErrorResponse(
                false,
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDetail(),
                null
        );
    }

    /**
     * 中文说明：错误附加数据。
     * 用于已冻结时返回解冻时间、维度缺失时返回缺失维度名、版本冲突时返回期望版本等。
     */
    public record ErrorExtra(
            String expectedVersion,
            String actualVersion,
            String missingDimension,
            Long unfreezeTimestamp,
            Double credibility,
            Integer truncatedCount
    ) {
    }
}
