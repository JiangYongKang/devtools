package com.devtools.abacpolicy;

import java.util.Collections;
import java.util.List;

/**
 * ABAC 策略对象。
 * 单策略内包含若干规则与一个默认动作。
 * 默认动作在所有规则未命中时生效；缺失默认动作时 Service 层输出 MISSING_DEFAULT 警告。
 */
public record Policy(
        String id,
        DefaultAction defaultAction,
        List<Rule> rules) {

    /** 中文说明：默认动作枚举；默认 DENY 对应零信任模型。 */
    public enum DefaultAction {
        ALLOW,
        DENY
    }

    public Policy {
        if (id == null || id.isEmpty()) {
            throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.INVALID_FORMAT,
                    "empty policy id",
                    "policy id must not be empty");
        }
        if (rules == null) {
            rules = List.of();
        }
        if (rules.size() > AbacPolicyLimits.MAX_RULES_PER_POLICY) {
            throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.SIZE_REJECTED,
                    "too many rules",
                    "max=" + AbacPolicyLimits.MAX_RULES_PER_POLICY + ", actual=" + rules.size());
        }
        rules = Collections.unmodifiableList(rules);
    }

    /**
     * 中文说明：总节点数；用于与 MAX_NODES_PER_POLICY 比较。
     * 最坏情况节点上界 = MAX_RULES_PER_POLICY * MAX_NESTING_DEPTH，实际由 Service 校验。
     */
    public int totalNodes() {
        int n = 0;
        for (Rule r : rules) {
            n += r.condition().nodeCount();
        }
        return n;
    }

    /**
     * 中文说明：最大嵌套深度；用于与 MAX_NESTING_DEPTH 比较。
     */
    public int maxDepth() {
        int d = 0;
        for (Rule r : rules) {
            d = Math.max(d, r.condition().depth());
        }
        return d;
    }
}
