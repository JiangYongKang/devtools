package com.devtools.amlalert;

import java.util.List;

/**
 * 反洗钱大额交易识别响应 DTO。
 * 包含阈值判定、折算占位、标记草案态、漏报或重复 witness 与版本绑定。
 * 禁止将「已标记」与「待人工复核」混为同一对外码而不带子状态字段。
 */
public record AmlAlertApiResponse(
        String transactionId,
        boolean thresholdBreached,
        double convertedAmount,
        String conversionCurrency,
        double conversionRate,
        String draftStatus,
        String draftSubStatus,
        String markingType,
        String idempotencyKey,
        List<FailureWitness> failureWitnesses,
        List<DuplicateWitness> duplicateWitnesses,
        String ruleVersion,
        String algorithmVersion,
        String scanBatchId,
        long scannedAt,
        int fieldCount,
        boolean fieldsTruncated,
        boolean success
) {

    /**
     * 中文说明：漏报 witness。
     * 已达阈值交易必须返回，禁止静默不标记而不给漏报 witness。
     * 排序规则：阈值级别降序 + 时间升序。
     */
    public record FailureWitness(
            String kind,
            String severity,
            String thresholdRule,
            String transactionId,
            String message,
            double thresholdValue,
            double actualValue,
            String detectedAt
    ) {
    }

    /**
     * 中文说明：重复上报 witness。
     * 同一幂等键重复登记时返回，用于监管报送审计。
     * 超过 MAX_DUPLICATE_WITNESSES 时按时间升序截断。
     */
    public record DuplicateWitness(
            String idempotencyKey,
            String previousDraftStatus,
            String previousMarkingType,
            long previousRegisteredAt,
            String message,
            String detectedAt
    ) {
    }
}
