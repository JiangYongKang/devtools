package com.devtools.abacpolicy;

import java.util.List;

/**
 * ABAC 策略分析 HTTP 请求体（外部门面）。
 * 与任务 135 RBAC 矩阵、137 OAuth2 scope 的字段语义差异：
 * - 135 使用 text + declaredPermissions + roleInheritance。
 * - 137 使用 scope + resourceIndicator。
 * - 本任务使用 policyText（JSON 策略占位）与 failOnConflict 开关；三包互不复写字段。
 */
public record AbacPolicyApiRequest(
        String policyId,
        String policyText,
        boolean failOnConflict) {
}

/**
 * 批量请求体。
 * 与单条请求共用字段 policyText/failOnConflict；批量部分失败时返回 partialFailureIndexes。
 */
record AbacPolicyBatchApiRequest(
        List<AbacPolicyApiRequest> items) {
}
