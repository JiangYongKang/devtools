package com.devtools.installmentplan;

import java.util.List;

/**
 * 分期计划生成 HTTP 请求体（外部门面）。
 * 与其他任务包（payvoucher/abacpolicy）的字段语义不重叠：
 * - 本任务使用 orderId/totalPrincipal/periodCount/annualRate/repaymentMethod/ruleVersion/idempotencyKey。
 * - repaymentMethod 取值：EQUAL_PRINCIPAL（等额本金）、EQUAL_PAYMENT（等额本息）。
 * - 禁止复述真实借款协议或身份证号字面。
 *
 * 提前结清占位须在注释与 DOC 一致：PREPAYMENT_PLACEHOLDER。
 */
public record InstallmentPlanApiRequest(
        String orderId,
        String totalPrincipal,
        int periodCount,
        String annualRate,
        String repaymentMethod,
        String ruleVersion,
        String idempotencyKey) {
}

/**
 * 批量请求体。
 * 与单条请求共用字段；批量部分失败时返回 partialFailures。
 */
record InstallmentPlanBatchApiRequest(
        List<InstallmentPlanApiRequest> items) {
}
