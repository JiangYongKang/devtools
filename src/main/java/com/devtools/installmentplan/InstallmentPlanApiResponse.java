package com.devtools.installmentplan;

import java.util.List;

/**
 * 分期计划生成响应体（单条）。
 * 字段覆盖期次明细、合计校验、差额 witness、不可生成原因与版本绑定。
 * 禁止将「计划已生成」与「参数不足无法生成」混为同一结果码而不带原因字段；
 * 成功时 source=CREATED/IDEMPOTENT_RETURN，失败时抛异常并在 detail 给出原因。
 *
 * 提前结清占位须在注释与 DOC 一致：PREPAYMENT_PLACEHOLDER。
 */
public record InstallmentPlanApiResponse(
        String orderId,
        String source,
        String planRuleVersion,
        String accountPeriodVersion,
        List<PeriodDetail> periods,
        SumCheck sumCheck,
        List<DiscrepancyWitness> discrepancyWitnesses,
        String idempotencyKey,
        String accountPeriodId,
        int versionSeq,
        String registeredAt,
        boolean success) {

    /**
     * 中文说明：期次明细占位。
     * periodNo 为 1-based 期序；principal/interest/totalAmount 为占位精度下可演算结果；
     * remainingPrincipal 为本期还款后剩余本金；prepaymentPlaceholder 提前结清占位与 DOC 一致。
     * 最坏情况期次数上界：MAX_PERIODS=60。
     */
    public record PeriodDetail(
            int periodNo,
            String principal,
            String interest,
            String totalAmount,
            String remainingPrincipal,
            String prepaymentPlaceholder) {
    }

    /**
     * 中文说明：合计校验。
     * principalSum 为各期本金之和；interestSum 为各期利息之和；totalAmountSum 为各期总额之和。
     * closed=true 表示合计闭合（差额为 0 或在精度容忍范围内）。
     * 差额超过精度容忍时 closed=false 且生成差额 witness。
     */
    public record SumCheck(
            String principalSum,
            String interestSum,
            String totalAmountSum,
            String expectedTotalPrincipal,
            boolean closed) {
    }

    /**
     * 中文说明：差额 witness。
     * kind=ROUNDING_RESIDUAL 表示舍入残差；absorbedPeriodNo 表示吸收残差的期次（默认尾期）。
     * expected 与 actual 的差值即残差金额。
     * 排序确定：按 periodNo 升序；保留条数上界 MAX_DISCREPANCY_WITNESSES=64。
     * 禁止对期次合计与本金不等静默通过而不给差额 witness。
     */
    public record DiscrepancyWitness(
            String kind,
            int absorbedPeriodNo,
            String expected,
            String actual,
            String difference) {
    }
}
