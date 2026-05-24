package com.devtools.helmvalues;

/**
 * Helm Values 合并锁定上界与数组策略枚举常量。
 * 所有数值由 DOC_193.md 声明为只读发布，禁止在运行时通过配置修改。
 *
 * 数组 merge 策略枚举：
 * - REPLACE：overlay 数组完全替换 base 数组（Helm 默认行为）
 * - MERGE_APPEND：overlay 数组追加到 base 数组尾部
 * - MERGE_PREPEND：overlay 数组插入到 base 数组头部
 * - MERGE_DEDUP：数组合并后去重（基于 equals 语义）
 *
 * 与其他任务包的职责差异：
 * - 本任务专注 Helm values YAML 深度合并与冲突检测
 * - 禁止跨包复写字段命名空间与错误码含义
 */
public final class HelmValuesLimits {

    /** 中文说明：YAML 最大嵌套深度守卫；超过后拒绝，避免栈递归与 DoS。 */
    public static final int MAX_NESTING_DEPTH = 32;

    /** 中文说明：单 values YAML 内键总数上界；用于防恶意键爆炸。 */
    public static final int MAX_KEY_COUNT = 1024;

    /** 中文说明：单 values YAML 最大字节数；超过直接拒绝，避免大内存占用。 */
    public static final int MAX_VALUES_BYTES = 131072;

    /** 中文说明：批量请求对数上界；超过直接返回 SIZE_REJECTED。 */
    public static final int MAX_BATCH_PAIRS = 16;

    /** 中文说明：空 overlay 空态码，用于显式标记 overlay 为空的情况。 */
    public static final String EMPTY_OVERLAY_CODE = "EMPTY_OVERLAY";

    /** 中文说明：深度截断标记，用于标记被深度守卫截断的路径。 */
    public static final String TRUNCATION_MARKER = "__TRUNCATED__";

    /** 中文说明：合并规则版本号，用于发布闸门审计对齐。 */
    public static final String MERGE_RULES_VERSION = "helm-values-merge-v1.0.0";

    /**
     * 中文说明：数组合并策略枚举。
     * 数组 merge 策略语义：
     * - REPLACE：overlay 数组完全替换 base 数组（Helm 默认行为）
     * - MERGE_APPEND：overlay 数组追加到 base 数组尾部
     * - MERGE_PREPEND：overlay 数组插入到 base 数组头部
     * - MERGE_DEDUP：数组合并后去重（基于 equals 语义）
     */
    public enum ArrayMergeStrategy {
        REPLACE,
        MERGE_APPEND,
        MERGE_PREPEND,
        MERGE_DEDUP
    }

    private HelmValuesLimits() {
    }
}
