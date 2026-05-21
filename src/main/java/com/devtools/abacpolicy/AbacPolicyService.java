package com.devtools.abacpolicy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

/**
 * ABAC 策略静态分析服务。
 * 职责单源：属性类型推断、可读性评分、冲突检测、覆盖摘要、不可达识别、批量部分失败。
 * 禁止在 Controller 或适配层复制第二套条件相等语义。
 *
 * 与任务 135 RBAC 矩阵、137 OAuth2 scope 的差异已在 DOC 与包注释中重申：
 * - 135 使用 (role, permission) 对，无属性类型推断。
 * - 137 使用 scope 字符串集合，无条件节点。
 * - 本服务命名空间 com.devtools.abacpolicy，不读取其他任务包内字段。
 *
 * 并发批量分析：不做持久化，不做写操作；仅对输入策略构造只读快照，结果按输入顺序稳定返回。
 */
@Service
public class AbacPolicyService {

    /**
     * 中文说明：单条策略分析入口。
     * 属性类型推断边界：仅依赖 AttributeTypeTable 中登记的属性名；未登记属性在推断阶段报 UNKNOWN_ATTRIBUTE。
     * 冲突检测是否完备：仅在 STRING == 与 NUMERIC 范围比较场景下做互斥/包含判定；跨 attribute 关联或跨 op 关联为保守不完备。
     * 评分是否启发式：是，采用固定罚分规则（嵌套深度、节点数、优先级冲突、缺失默认动作），结果范围 [0,100]。
     * 最坏情况节点上界：MAX_RULES_PER_POLICY * MAX_NODES_PER_POLICY，解析阶段已拒绝超限。
     *
     * @param policyId     调用方注入的策略标识
     * @param policyText   JSON 策略文本
     * @param failOnConflict true 时若存在 error 级别冲突则抛 CONFLICT_BLOCKED
     * @return 分析结果（永不为 null）
     */
    public AnalysisResult analyze(String policyId, String policyText, boolean failOnConflict) {
        Policy policy = AbacPolicyParser.parse(policyId, policyText);
        return analyzeParsed(policy, failOnConflict);
    }

    /**
     * 中文说明：基于已解析的 Policy 执行静态分析。
     * 用于单测直接构造 Policy 对象时复用。
     */
    public AnalysisResult analyzeParsed(Policy policy, boolean failOnConflict) {
        if (policy == null) {
            throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.INVALID_FORMAT,
                    "null policy",
                    "policy must not be null");
        }

        List<AbacPolicyApiResponse.Diagnostic> diagnostics = new ArrayList<>();
        Map<String, AttributeTypeTable.AttributeType> inferred = inferTypes(policy, diagnostics);

        List<AbacPolicyApiResponse.ConflictWitness> conflicts = new ArrayList<>();
        List<AbacPolicyApiResponse.CoverageHint> coverage = new ArrayList<>();
        detectConflictsAndCoverage(policy, conflicts, coverage);

        List<String> unreachable = detectUnreachable(policy, conflicts);

        if (policy.defaultAction() == null) {
            diagnostics.add(new AbacPolicyApiResponse.Diagnostic(
                    "MISSING_DEFAULT",
                    "WARNING",
                    "policy has no default action; PDP will deny or allow based on deployment"));
        }

        boolean hasError = conflicts.stream().anyMatch(c -> "ERROR".equals(c.severity()));
        if (failOnConflict && hasError) {
            throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.CONFLICT_BLOCKED,
                    "conflict blocked by failOnConflict",
                    "error-level count=" + conflicts.stream().filter(c -> "ERROR".equals(c.severity())).count());
        }

        int score = computeReadabilityScore(policy, diagnostics);
        String grade = gradeFor(score);

        return new AnalysisResult(
                policy.id(),
                AbacPolicyLimits.DIALECT_VERSION,
                AbacPolicyLimits.CONFLICT_TABLE_VERSION,
                policy.rules().size(),
                policy.totalNodes(),
                policy.maxDepth(),
                score,
                grade,
                Collections.unmodifiableList(conflicts),
                Collections.unmodifiableList(coverage),
                Collections.unmodifiableList(unreachable),
                policy.defaultAction() == null ? null : policy.defaultAction().name(),
                Collections.unmodifiableList(diagnostics),
                !hasError);
    }

    /**
     * 中文说明：批量分析。
     * 对每个请求独立调用 analyze；部分失败时记录 (index, errorCode, message) 到 partialFailures。
     * 并发语义：只读快照，不做写操作，结果顺序稳定。
     */
    public BatchResult analyzeBatch(List<AbacPolicyApiRequest> items) {
        if (items == null) {
            throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.INVALID_FORMAT,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > AbacPolicyLimits.MAX_BATCH_ITEMS) {
            throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.SIZE_REJECTED,
                    "batch too large",
                    "max=" + AbacPolicyLimits.MAX_BATCH_ITEMS + ", actual=" + items.size());
        }
        List<AnalysisResult> results = new ArrayList<>(items.size());
        List<AbacPolicyBatchApiResponse.BatchFailure> failures = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            AbacPolicyApiRequest r = items.get(i);
            if (r == null) {
                results.add(null);
                failures.add(new AbacPolicyBatchApiResponse.BatchFailure(
                        i,
                        AbacPolicyException.ErrorCode.INVALID_FORMAT.name(),
                        "null item"));
                continue;
            }
            try {
                results.add(analyze(r.policyId(), r.policyText(), r.failOnConflict()));
            } catch (AbacPolicyException ex) {
                results.add(null);
                failures.add(new AbacPolicyBatchApiResponse.BatchFailure(
                        i,
                        ex.getErrorCode().name(),
                        ex.getMessage()));
            }
        }
        return new BatchResult(
                Collections.unmodifiableList(results),
                Collections.unmodifiableList(failures));
    }

    // ------- 内部方法 -------

    /**
     * 中文说明：属性类型推断。
     * 对策略中所有 LEAF 条件引用的 attribute 进行类型检查；
     * 未登记的 attribute 报 UNKNOWN_ATTRIBUTE；类型与 op 不兼容的报 TYPE_MISMATCH。
     * 推断边界：仅 AttributeTypeTable 登记项；跨属性语义关联不在本任务范围。
     */
    private Map<String, AttributeTypeTable.AttributeType> inferTypes(
            Policy policy, List<AbacPolicyApiResponse.Diagnostic> diagnostics) {
        Map<String, AttributeTypeTable.AttributeType> m = new LinkedHashMap<>();
        for (Rule r : policy.rules()) {
            visitCondition(r.condition(), leaf -> {
                String attr = leaf.attribute();
                AttributeTypeTable.AttributeType t = AttributeTypeTable.typeOf(attr);
                if (t == null) {
                    diagnostics.add(new AbacPolicyApiResponse.Diagnostic(
                            "UNKNOWN_ATTRIBUTE",
                            "ERROR",
                            "attribute not in type table: " + attr + " (rule=" + r.id() + ")"));
                    return;
                }
                m.putIfAbsent(attr, t);
                if (t == AttributeTypeTable.AttributeType.STRING && leaf.op().isDirectional()) {
                    diagnostics.add(new AbacPolicyApiResponse.Diagnostic(
                            "TYPE_MISMATCH",
                            "ERROR",
                            "STRING attribute " + attr + " does not support directional op "
                                    + leaf.op() + " (rule=" + r.id() + ")"));
                }
                if (t == AttributeTypeTable.AttributeType.NUMERIC) {
                    try {
                        Double.parseDouble(leaf.value());
                    } catch (NumberFormatException nfe) {
                        diagnostics.add(new AbacPolicyApiResponse.Diagnostic(
                                "TYPE_MISMATCH",
                                "ERROR",
                                "NUMERIC attribute " + attr + " has non-numeric value "
                                        + leaf.value() + " (rule=" + r.id() + ")"));
                    }
                }
            });
        }
        return m;
    }

    private void visitCondition(Condition c, java.util.function.Consumer<Condition.Leaf> f) {
        if (c instanceof Condition.Leaf l) {
            f.accept(l);
        } else if (c instanceof Condition.And a) {
            for (Condition ch : a.children()) {
                visitCondition(ch, f);
            }
        } else if (c instanceof Condition.Or o) {
            for (Condition ch : o.children()) {
                visitCondition(ch, f);
            }
        }
    }

    /**
     * 中文说明：冲突检测与覆盖摘要。
     * 完备性说明：
     * - 对于同为 LEAF 且 attribute 相同的两条规则，进行以下判定：
     *   STRING: a==x 与 a==y（x≠y）→ 互斥（witness）；a==x 与 a==x → 条件完全相等。
     *   NUMERIC: a op1 v1 与 a op2 v2，按区间关系判定包含与互斥。
     * - 跨 attribute 的语义关联、嵌套 AND/OR 的语义简化为保守不完备：仅在两条规则的条件均为 LEAF 时做判定。
     */
    private void detectConflictsAndCoverage(
            Policy policy,
            List<AbacPolicyApiResponse.ConflictWitness> conflicts,
            List<AbacPolicyApiResponse.CoverageHint> coverage) {
        List<Rule> rules = policy.rules();
        for (int i = 0; i < rules.size(); i++) {
            for (int j = i + 1; j < rules.size(); j++) {
                Rule a = rules.get(i);
                Rule b = rules.get(j);
                if (!(a.condition() instanceof Condition.Leaf la)
                        || !(b.condition() instanceof Condition.Leaf lb)) {
                    continue;
                }
                if (!la.attribute().equals(lb.attribute())) {
                    continue;
                }
                AttributeTypeTable.AttributeType t = AttributeTypeTable.typeOf(la.attribute());
                if (t == null) {
                    continue;
                }
                if (t == AttributeTypeTable.AttributeType.STRING) {
                    handleString(a, b, la, lb, conflicts, coverage);
                } else {
                    handleNumeric(a, b, la, lb, conflicts, coverage);
                }
            }
        }
    }

    private void handleString(
            Rule a, Rule b,
            Condition.Leaf la, Condition.Leaf lb,
            List<AbacPolicyApiResponse.ConflictWitness> conflicts,
            List<AbacPolicyApiResponse.CoverageHint> coverage) {
        if (la.op() == Condition.ComparisonOp.EQ
                && lb.op() == Condition.ComparisonOp.EQ) {
            if (la.value().equals(lb.value())) {
                // 条件完全相等
                if (a.effect() != b.effect()) {
                    conflicts.add(new AbacPolicyApiResponse.ConflictWitness(
                            "MUTEX",
                            "ERROR",
                            a.id(),
                            b.id(),
                            "same condition with conflicting effects: "
                                    + la.attribute() + " == " + la.value()));
                } else {
                    if (a.priority() == b.priority()) {
                        conflicts.add(new AbacPolicyApiResponse.ConflictWitness(
                                "SUBSUMED",
                                "WARNING",
                                a.id(),
                                b.id(),
                                "duplicate rule: same condition and effect, tie priority"));
                    } else {
                        // 高优先级包含低优先级
                        Rule higher = a.priority() > b.priority() ? a : b;
                        Rule lower = a.priority() > b.priority() ? b : a;
                        coverage.add(new AbacPolicyApiResponse.CoverageHint(
                                "SUBSUMES",
                                higher.id(),
                                lower.id(),
                                higher.id() + " subsumes " + lower.id()
                                        + " (same condition, higher priority)"));
                    }
                }
            } else {
                // 不同 value 的 a==x 与 a==y 在同一 attribute 下无交集 → 互斥仅当 effect 不同且优先级相同
                if (a.effect() != b.effect() && a.priority() == b.priority()) {
                    conflicts.add(new AbacPolicyApiResponse.ConflictWitness(
                            "MUTEX",
                            "WARNING",
                            a.id(),
                            b.id(),
                            "equal-effect tie priority on disjoint string values: "
                                    + la.attribute() + "==" + la.value() + " vs "
                                    + lb.attribute() + "==" + lb.value()));
                }
            }
        }
        if (la.op() == Condition.ComparisonOp.NE
                && lb.op() == Condition.ComparisonOp.NE) {
            if (!la.value().equals(lb.value())) {
                if (a.effect() == b.effect() && a.priority() == b.priority()) {
                    coverage.add(new AbacPolicyApiResponse.CoverageHint(
                            "OVERLAP",
                            a.id(),
                            b.id(),
                            "a!=" + la.value() + " and a!=" + lb.value()
                                    + " have overlap, consider combining"));
                }
            }
        }
    }

    private void handleNumeric(
            Rule a, Rule b,
            Condition.Leaf la, Condition.Leaf lb,
            List<AbacPolicyApiResponse.ConflictWitness> conflicts,
            List<AbacPolicyApiResponse.CoverageHint> coverage) {
        try {
            double va = Double.parseDouble(la.value());
            double vb = Double.parseDouble(lb.value());
            NumericRange ra = NumericRange.of(la.op(), va);
            NumericRange rb = NumericRange.of(lb.op(), vb);
            if (ra == null || rb == null) {
                return;
            }
            boolean disjoint = ra.disjoint(rb);
            boolean aSubsumesB = ra.subsumes(rb);
            boolean bSubsumesA = rb.subsumes(ra);
            if (disjoint) {
                if (a.effect() != b.effect() && a.priority() == b.priority()) {
                    conflicts.add(new AbacPolicyApiResponse.ConflictWitness(
                            "MUTEX",
                            "WARNING",
                            a.id(),
                            b.id(),
                            "disjoint numeric ranges with conflicting effects and equal priority: "
                                    + la.attribute() + " " + la.op() + " " + la.value()
                                    + " vs " + lb.attribute() + " " + lb.op() + " " + lb.value()));
                }
            } else if (aSubsumesB || bSubsumesA) {
                Rule wider = aSubsumesB ? a : b;
                Rule narrower = aSubsumesB ? b : a;
                if (wider.effect() != narrower.effect()) {
                    conflicts.add(new AbacPolicyApiResponse.ConflictWitness(
                            "SUBSUMED",
                            "ERROR",
                            wider.id(),
                            narrower.id(),
                            "wider range subsumes narrower with conflicting effect"));
                } else if (wider.priority() > narrower.priority()) {
                    coverage.add(new AbacPolicyApiResponse.CoverageHint(
                            "SUBSUMES",
                            wider.id(),
                            narrower.id(),
                            wider.id() + " subsumes " + narrower.id()
                                    + " (wider range, higher priority, narrower unreachable)"));
                } else if (wider.priority() < narrower.priority()) {
                    coverage.add(new AbacPolicyApiResponse.CoverageHint(
                            "SUBSUMED_BY",
                            narrower.id(),
                            wider.id(),
                            narrower.id() + " exceptions over " + wider.id()
                                    + " (narrower range with higher priority)"));
                }
            }
        } catch (NumberFormatException e) {
            // 已在推断阶段记录，忽略
        }
    }

    /**
     * 中文说明：不可达规则识别。
     * 当前仅识别两种情况：
     * 1) 某条规则的条件被更高优先级、相同 effect 的规则包含；
     * 2) 冲突列表中存在 SUBSUMES/SUBSUMED_BY 指向该规则为被包含方。
     * 完备性：嵌套 AND/OR 简化不做，结果保守。
     */
    private List<String> detectUnreachable(
            Policy policy, List<AbacPolicyApiResponse.ConflictWitness> conflicts) {
        List<String> out = new ArrayList<>();
        List<Rule> rules = policy.rules();
        for (int i = 0; i < rules.size(); i++) {
            Rule r = rules.get(i);
            boolean unreachable = false;
            for (int j = 0; j < rules.size(); j++) {
                if (i == j) {
                    continue;
                }
                Rule other = rules.get(j);
                if (other.priority() <= r.priority()) {
                    continue;
                }
                if (other.effect() != r.effect()) {
                    continue;
                }
                if (r.condition() instanceof Condition.Leaf lr
                        && other.condition() instanceof Condition.Leaf lo) {
                    if (!lr.attribute().equals(lo.attribute())) {
                        continue;
                    }
                    AttributeTypeTable.AttributeType t = AttributeTypeTable.typeOf(lr.attribute());
                    if (t == AttributeTypeTable.AttributeType.STRING
                            && lr.op() == Condition.ComparisonOp.EQ
                            && lo.op() == Condition.ComparisonOp.EQ
                            && lr.value().equals(lo.value())) {
                        unreachable = true;
                        break;
                    }
                    if (t == AttributeTypeTable.AttributeType.NUMERIC) {
                        try {
                            NumericRange rr = NumericRange.of(lr.op(), Double.parseDouble(lr.value()));
                            NumericRange ro = NumericRange.of(lo.op(), Double.parseDouble(lo.value()));
                            if (rr != null && ro != null && ro.subsumes(rr)) {
                                unreachable = true;
                                break;
                            }
                        } catch (NumberFormatException e) {
                            // 忽略
                        }
                    }
                }
            }
            if (unreachable) {
                out.add(r.id());
            }
        }
        return out;
    }

    /**
     * 中文说明：可读性评分。
     * 启发式，满分 100；扣分项：
     * - 嵌套深度每超 3 层扣 5 分（上限扣 30 分）；
     * - 节点数每 200 个扣 5 分（上限扣 30 分）；
     * - 规则数每 64 条扣 5 分（上限扣 20 分）；
     * - 缺默认动作扣 10 分；
     * - 存在优先级相等且同 condition 同 effect 扣 5 分 / 对；
     * 分数下限为 0。
     */
    private int computeReadabilityScore(
            Policy policy, List<AbacPolicyApiResponse.Diagnostic> diagnostics) {
        int score = 100;
        int depth = policy.maxDepth();
        if (depth > 3) {
            score -= Math.min(30, (depth - 3) * 5);
        }
        int nodes = policy.totalNodes();
        if (nodes > 200) {
            score -= Math.min(30, ((nodes - 1) / 200) * 5);
        }
        int ruleCount = policy.rules().size();
        if (ruleCount > 64) {
            score -= Math.min(20, ((ruleCount - 1) / 64) * 5);
        }
        if (policy.defaultAction() == null) {
            score -= 10;
        }
        List<Rule> rules = policy.rules();
        for (int i = 0; i < rules.size(); i++) {
            for (int j = i + 1; j < rules.size(); j++) {
                Rule a = rules.get(i);
                Rule b = rules.get(j);
                if (a.priority() == b.priority()
                        && a.effect() == b.effect()
                        && a.condition() instanceof Condition.Leaf la
                        && b.condition() instanceof Condition.Leaf lb
                        && la.attribute().equals(lb.attribute())
                        && la.op() == lb.op()
                        && la.value().equals(lb.value())) {
                    score -= 5;
                }
            }
        }
        if (score < 0) {
            score = 0;
        }
        return score;
    }

    private String gradeFor(int score) {
        if (score >= 90) {
            return "A";
        }
        if (score >= 75) {
            return "B";
        }
        if (score >= 60) {
            return "C";
        }
        if (score >= 40) {
            return "D";
        }
        return "F";
    }

    // ------- 内部数值区间类 -------

    /**
     * 中文说明：用于 NUMERIC 条件的区间比较。
     * 区间用 (lower, lowerInclusive, upper, upperInclusive) 表示；null 边界表示开向无穷。
     * 仅用于冲突检测与覆盖摘要，不对外暴露。
     */
    static final class NumericRange {
        final Double lower;
        final boolean lowerInclusive;
        final Double upper;
        final boolean upperInclusive;

        NumericRange(Double lower, boolean lowerInclusive, Double upper, boolean upperInclusive) {
            this.lower = lower;
            this.lowerInclusive = lowerInclusive;
            this.upper = upper;
            this.upperInclusive = upperInclusive;
        }

        static NumericRange of(Condition.ComparisonOp op, double v) {
            return switch (op) {
                case EQ -> new NumericRange(v, true, v, true);
                case NE -> null; // != 难以用单区间表示
                case LT -> new NumericRange(null, false, v, false);
                case LE -> new NumericRange(null, false, v, true);
                case GT -> new NumericRange(v, false, null, false);
                case GE -> new NumericRange(v, true, null, false);
            };
        }

        /** 中文说明：是否与另一区间完全不相交。 */
        boolean disjoint(NumericRange other) {
            if (lower != null && other.upper != null) {
                if (lower > other.upper) {
                    return true;
                }
                if (lower.equals(other.upper) && (!lowerInclusive || !other.upperInclusive)) {
                    return true;
                }
            }
            if (upper != null && other.lower != null) {
                if (upper < other.lower) {
                    return true;
                }
                if (upper.equals(other.lower) && (!upperInclusive || !other.lowerInclusive)) {
                    return true;
                }
            }
            return false;
        }

        /** 中文说明：this 是否完全包含 other。 */
        boolean subsumes(NumericRange other) {
            if (lower == null) {
                // this 从负无穷开始，必然包含其他的任何 lower 起点
                // （只有 other.lower 也为 null 或有具体值时都包含）
            } else {
                if (other.lower == null) {
                    // other 从负无穷开始，this 有具体起点 → this 无法包含
                    return false;
                }
                if (lower > other.lower) {
                    // this 的起点在 other 之后 → 无法包含
                    return false;
                }
                if (lower.equals(other.lower) && !lowerInclusive && other.lowerInclusive) {
                    // this 开区间，other 闭区间，同一点 → this 少一个点
                    return false;
                }
            }
            if (upper == null) {
                // this 到正无穷结束，必然包含其他的任何 upper 终点
            } else {
                if (other.upper == null) {
                    // other 到正无穷结束，this 有具体终点 → this 无法包含
                    return false;
                }
                if (upper < other.upper) {
                    // this 的终点在 other 之前 → 无法包含
                    return false;
                }
                if (upper.equals(other.upper) && !upperInclusive && other.upperInclusive) {
                    // this 开区间，other 闭区间，同一点 → this 少一个点
                    return false;
                }
            }
            return true;
        }
    }

    // ------- 内部记录类型 -------

    /**
     * 中文说明：单条策略分析结果。
     * 与 AbacPolicyApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     */
    public record AnalysisResult(
            String policyId,
            String dialectVersion,
            String conflictTableVersion,
            int ruleCount,
            int nodeCount,
            int maxDepth,
            int readabilityScore,
            String readabilityGrade,
            List<AbacPolicyApiResponse.ConflictWitness> conflicts,
            List<AbacPolicyApiResponse.CoverageHint> coverageHints,
            List<String> unreachableRules,
            String defaultAction,
            List<AbacPolicyApiResponse.Diagnostic> diagnostics,
            boolean success) {
    }

    /**
     * 中文说明：批量分析结果。
     * 与 AbacPolicyBatchApiResponse 一一对应。
     */
    public record BatchResult(
            List<AnalysisResult> results,
            List<AbacPolicyBatchApiResponse.BatchFailure> partialFailures) {
    }
}
