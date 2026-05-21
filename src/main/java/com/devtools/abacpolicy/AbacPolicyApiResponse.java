package com.devtools.abacpolicy;

import java.util.List;

/**
 * ABAC 策略分析响应体（单条）。
 * 字段覆盖可读性评分、冲突列表、覆盖摘要、不可达规则、默认动作缺失提示。
 * warning 与 error 分离，严重级别通过 severity 字段区分，禁止混为同一输出而不带级别。
 */
public record AbacPolicyApiResponse(
        String policyId,
        String dialectVersion,
        String conflictTableVersion,
        int ruleCount,
        int nodeCount,
        int maxDepth,
        int readabilityScore,
        String readabilityGrade,
        List<ConflictWitness> conflicts,
        List<CoverageHint> coverageHints,
        List<String> unreachableRules,
        String defaultAction,
        List<Diagnostic> diagnostics,
        boolean success) {

    /**
     * 中文说明：冲突 witness。
     * severity 取值 ERROR（阻断发布）或 WARNING（提示不阻断）。
     * kind 取值 MUTEX（互斥）或 SUBSUMED（包含）。
     */
    public record ConflictWitness(
            String kind,
            String severity,
            String ruleA,
            String ruleB,
            String message) {
    }

    /**
     * 中文说明：覆盖关系摘要。
     * 描述一条规则的条件被另一条规则包含（subsumes）或被包含（subsumedBy）。
     */
    public record CoverageHint(
            String kind,
            String ruleA,
            String ruleB,
            String message) {
    }

    /**
     * 中文说明：通用诊断条目。
     * code 用于与 DOC 错误体字段对齐；severity 取值 WARNING 或 ERROR。
     */
    public record Diagnostic(
            String code,
            String severity,
            String message) {
    }
}
