package com.devtools.abacpolicy;

import java.util.Collections;
import java.util.List;

/**
 * ABAC 策略条件节点。
 * 条件仅支持两类形态：
 * - LEAF：`attribute op value`，op 取自 ComparisonOp，value 为原始字面量字符串。
 * - AND / OR：子条件列表，用于布尔组合。
 *
 * 方言子集不支持 NOT、forall、exists、集合包含等构造，出现时解析阶段以 UNSUPPORTED_CONSTRUCT 拒绝。
 * 冲突检测完备性：仅针对同 attribute + op 组合的 STRING 值相等或 NUMERIC 边界比较做互斥/包含判定，
 * 跨 attribute 的语义关联不在本任务范围，属于保守不完备。
 */
public sealed interface Condition {

    /** 中文说明：返回该子树的节点总数（含自身），用于节点上界守卫。 */
    int nodeCount();

    /** 中文说明：返回最大嵌套深度；叶子节点为 1。 */
    int depth();

    /**
     * 中文说明：比较操作符枚举。
     * 语义范围：STRING 类型仅支持 ==/!=；NUMERIC 支持全集。
     */
    enum ComparisonOp {
        EQ,
        NE,
        LT,
        LE,
        GT,
        GE;

        /** 中文说明：从字符串解析，不识别未知符号。 */
        public static ComparisonOp from(String s) {
            return switch (s) {
                case "==" -> EQ;
                case "!=" -> NE;
                case "<" -> LT;
                case "<=" -> LE;
                case ">" -> GT;
                case ">=" -> GE;
                default -> null;
            };
        }

        /** 中文说明：是否为方向型比较（用于包含关系判定）。 */
        public boolean isDirectional() {
            return this == LT || this == LE || this == GT || this == GE;
        }

        /** 中文说明：取反后得到的等价操作符；不支持的取反返回 null。 */
        public ComparisonOp negate() {
            return switch (this) {
                case EQ -> NE;
                case NE -> EQ;
                case LT -> GE;
                case LE -> GT;
                case GT -> LE;
                case GE -> LT;
            };
        }
    }

    /**
     * 叶子条件。
     * 类型推断边界：attribute 在 AttributeTypeTable 中登记且与 op 兼容；
     * 否则 Service 层抛出 TYPE_MISMATCH。
     */
    record Leaf(String attribute, ComparisonOp op, String value) implements Condition {
        public Leaf {
            if (attribute == null || attribute.isEmpty()) {
                throw new AbacPolicyException(
                        AbacPolicyException.ErrorCode.INVALID_FORMAT,
                        "empty attribute",
                        "attribute must not be empty");
            }
            if (op == null) {
                throw new AbacPolicyException(
                        AbacPolicyException.ErrorCode.INVALID_FORMAT,
                        "null operator",
                        "op must not be null");
            }
            if (value == null) {
                throw new AbacPolicyException(
                        AbacPolicyException.ErrorCode.INVALID_FORMAT,
                        "null value",
                        "value must not be null");
            }
            if (attribute.length() > AbacPolicyLimits.MAX_IDENTIFIER_CHARS
                    || value.length() > AbacPolicyLimits.MAX_IDENTIFIER_CHARS) {
                throw new AbacPolicyException(
                        AbacPolicyException.ErrorCode.SIZE_REJECTED,
                        "identifier too large",
                        "max=" + AbacPolicyLimits.MAX_IDENTIFIER_CHARS);
            }
        }

        @Override
        public int nodeCount() {
            return 1;
        }

        @Override
        public int depth() {
            return 1;
        }
    }

    /**
     * AND 组合节点。
     * 子条件不可为空；空子条件在解析阶段以 INVALID_FORMAT 拒绝。
     */
    record And(List<Condition> children) implements Condition {
        public And {
            if (children == null || children.isEmpty()) {
                throw new AbacPolicyException(
                        AbacPolicyException.ErrorCode.INVALID_FORMAT,
                        "empty AND children",
                        "AND must have at least one child");
            }
            children = Collections.unmodifiableList(children);
        }

        @Override
        public int nodeCount() {
            int n = 1;
            for (Condition c : children) {
                n += c.nodeCount();
            }
            return n;
        }

        @Override
        public int depth() {
            int d = 1;
            for (Condition c : children) {
                d = Math.max(d, 1 + c.depth());
            }
            return d;
        }
    }

    /**
     * OR 组合节点。
     * 子条件不可为空；空子条件在解析阶段以 INVALID_FORMAT 拒绝。
     */
    record Or(List<Condition> children) implements Condition {
        public Or {
            if (children == null || children.isEmpty()) {
                throw new AbacPolicyException(
                        AbacPolicyException.ErrorCode.INVALID_FORMAT,
                        "empty OR children",
                        "OR must have at least one child");
            }
            children = Collections.unmodifiableList(children);
        }

        @Override
        public int nodeCount() {
            int n = 1;
            for (Condition c : children) {
                n += c.nodeCount();
            }
            return n;
        }

        @Override
        public int depth() {
            int d = 1;
            for (Condition c : children) {
                d = Math.max(d, 1 + c.depth());
            }
            return d;
        }
    }
}
