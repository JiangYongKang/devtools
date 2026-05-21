package com.devtools.abacpolicy;

/**
 * ABAC 策略锁定上界与方言子集常量。
 * 所有数值由 DOC 声明为只读发布，禁止在运行时通过配置修改。
 * 与任务 135 RBAC、137 OAuth2 scope 的上界无复写关系：
 * - 135 最大权限数 4096；本任务最大规则数 512，语义正交。
 * - 137 最大 scope 数 64；本任务最大批量条数 32，数值不共享。
 */
public final class AbacPolicyLimits {

    /** 中文说明：单策略最大规则数；超过后解析阶段拒绝，不进入冲突检测。 */
    public static final int MAX_RULES_PER_POLICY = 512;

    /** 中文说明：单策略内所有条件节点总数（叶子 + 组合）的上界，用于防恶意嵌套。 */
    public static final int MAX_NODES_PER_POLICY = 8192;

    /** 中文说明：条件表达式嵌套深度守卫；超过后拒绝，避免栈递归。 */
    public static final int MAX_NESTING_DEPTH = 32;

    /** 中文说明：批量请求条数上界；超过直接返回 SIZE_REJECTED。 */
    public static final int MAX_BATCH_ITEMS = 32;

    /** 中文说明：标识符最长 ASCII 字符数；attribute 名、value 字面量均受此约束。 */
    public static final int MAX_IDENTIFIER_CHARS = 128;

    /** 中文说明：方言子集版本号，仅支持 V1，运行时不可变。 */
    public static final String DIALECT_VERSION = "abac-dialect-v1.0.0";

    /** 中文说明：冲突类型表版本号，用于发布闸门审计对齐。 */
    public static final String CONFLICT_TABLE_VERSION = "conflict-type-v1.0.0";

    private AbacPolicyLimits() {
    }
}
