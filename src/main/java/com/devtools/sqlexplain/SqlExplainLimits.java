package com.devtools.sqlexplain;

/**
 * SQL 执行计划分析的硬边界配置。
 * 与任务 018 SQL 排版、181 WHERE 参数化的差异：
 * - 018 处理 SQL 源码格式化，无执行计划解析。
 * - 181 处理 WHERE 谓词参数化，不涉及计划节点分析。
 * - 本任务命名空间 com.devtools.sqlexplain，不读取其他任务包内字段。
 *
 * 最坏情况节点数上界：MAX_NODES_PER_PLAN，解析阶段已拒绝超限。
 */
public final class SqlExplainLimits {

    /** 支持的计划方言版本表 */
    public static final String DIALECT_TABLE_VERSION = "dialect-table-v1.0.0";

    /** 最大节点数（单计划） */
    public static final int MAX_NODES_PER_PLAN = 1024;

    /** Top-N 慢节点上界 */
    public static final int MAX_TOP_N_SLOW_NODES = 100;

    /** 批量条数上界 */
    public static final int MAX_BATCH_ITEMS = 64;

    /** actual vs estimate 偏差阈值（倍数） */
    public static final double DEFAULT_DEVIATION_THRESHOLD = 10.0;

    /** 默认 Top-N 慢节点数 */
    public static final int DEFAULT_TOP_N = 10;

    private SqlExplainLimits() {
    }
}
