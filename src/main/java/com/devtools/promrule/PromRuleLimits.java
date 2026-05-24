package com.devtools.promrule;

/**
 * Prometheus 告警规则解析锁定上界与常量表。
 * 所有数值由 DOC 声明为只读发布，禁止在运行时通过配置修改。
 *
 * 与其他任务的上界无复写关系：
 * - 本任务专注于 PromQL 表达式静态解析，不做实际 series 查询
 * - 高 cardinality 启发式阈值基于 label 数量与正则 matcher 复杂度
 * - 并发批量解析只读输入快照，不做写操作
 *
 * 静态解析 disclaimer：本服务仅做表达式文本静态分析，不连接 Prometheus 做实时 series 采样。
 */
public final class PromRuleLimits {

    /** 中文说明：单批次最大规则数；超过后直接返回 SIZE_REJECTED，防批量攻击。 */
    public static final int MAX_RULES_PER_BATCH = 32;

    /** 中文说明：单条 expr 最大字节数；超过后截断并标记 exprTruncated，防恶意超长表达式。 */
    public static final int MAX_EXPR_BYTES = 8192;

    /** 中文说明：单批次总字节数上界；超过直接拒绝。 */
    public static final int MAX_BATCH_TOTAL_BYTES = 262144;

    /** 中文说明：高 cardinality 启发式阈值：label matcher 数量超过此值触发警告。 */
    public static final int HIGH_CARD_LABEL_COUNT_THRESHOLD = 8;

    /** 中文说明：高 cardinality 启发式阈值：包含正则 matcher 且未指定 instance/job 时触发。 */
    public static final boolean HIGH_CARD_REGEX_WITHOUT_INSTANCE = true;

    /** 中文说明：解析深度守卫；嵌套子查询/聚合超过此深度时截断显示。 */
    public static final int MAX_PARSE_DEPTH = 16;

    /** 中文说明：函数支持表版本号，用于发布闸门审计对齐，锁定后不可变。 */
    public static final String FUNCTION_TABLE_VERSION = "promql-function-table-v1.0.0";

    /** 中文说明：摘要协议版本号，与其他任务版本语义独立。 */
    public static final String SUMMARY_VERSION = "promrule-summary-v1.0.0";

    /** 中文说明：recording rule 占位策略：仅记录规则名与表达式摘要，不展开计算。 */
    public static final String RECORDING_RULE_STRATEGY = "NAME_AND_SUMMARY_ONLY";

    private PromRuleLimits() {
    }
}
