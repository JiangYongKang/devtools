package com.devtools.abacpolicy;

/**
 * ABAC 策略规则。
 * 一条规则由 id、effect、priority 与条件树组成。
 * effect 仅 ALLOW 或 DENY，互斥对的 witness 在 Service 层生成。
 */
public record Rule(String id, Effect effect, int priority, Condition condition) {

    /** 中文说明：规则动作枚举；DENY 覆盖 ALLOW 当优先级相同且条件冲突。 */
    public enum Effect {
        ALLOW,
        DENY
    }

    public Rule {
        if (id == null || id.isEmpty()) {
            throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.INVALID_FORMAT,
                    "empty rule id",
                    "rule id must not be empty");
        }
        if (effect == null) {
            throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.INVALID_FORMAT,
                    "null effect",
                    "effect must be ALLOW or DENY");
        }
        if (condition == null) {
            throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.INVALID_FORMAT,
                    "null condition",
                    "condition must not be null");
        }
        if (id.length() > AbacPolicyLimits.MAX_IDENTIFIER_CHARS) {
            throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.SIZE_REJECTED,
                    "rule id too large",
                    "max=" + AbacPolicyLimits.MAX_IDENTIFIER_CHARS);
        }
    }
}
