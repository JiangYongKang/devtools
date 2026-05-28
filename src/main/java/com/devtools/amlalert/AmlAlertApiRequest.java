package com.devtools.amlalert;

import java.util.List;
import java.util.Map;

/**
 * 反洗钱大额交易识别请求 DTO。
 * 交易数据由调用方注入占位，不连接真实核心业务系统。
 * 标记与报送均为登记占位，生产报送联调写在 DOC。
 */
public record AmlAlertApiRequest(
        String transactionId,
        String ruleVersion,
        String scanBatchId,
        String transactionDate,
        String currency,
        double transactionAmount,
        double dailyCumulativeAmount,
        String markingType,
        Map<String, String> transactionFields,
        List<String> relatedPartyIds,
        String reporter
) {

    /**
     * 中文说明：批量扫描/登记请求。
     * 支持部分失败，失败项通过 partialFailures 返回索引与错误信息。
     * 便于合规与稽核对齐。
     */
    public record BatchRequest(
            List<AmlAlertApiRequest> items
    ) {
    }
}
