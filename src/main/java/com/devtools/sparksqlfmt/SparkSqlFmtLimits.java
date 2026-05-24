package com.devtools.sparksqlfmt;

/**
 * Spark SQL 格式化锁定上界与方言子集常量。
 * 所有数值由 DOC 声明为只读发布，禁止在运行时通过配置修改。
 *
 * 与任务 018 SQL 排版、190 Flink SQL 的上界无复写关系：
 * - 018 支持多方言（ANSI/MySQL/PostgreSQL/Oracle/SQLServer），本任务仅支持 Spark SQL 方言切片。
 * - 190 面向 Flink 流处理 SQL，窗口/CTE 规则与本任务版本化隔离。
 * - 本任务最大嵌套深度 16，单片段 512KB，批量 16 条，数值不与其他任务共享。
 */
public final class SparkSqlFmtLimits {

    /**
     * 中文说明：最大括号嵌套深度；超过后解析阶段拒绝，避免栈递归与性能雪崩。
     * 最坏情况：每层嵌套产生 O(n) 缩进计算，16 层为安全上界。
     */
    public static final int MAX_NESTING_DEPTH = 16;

    /**
     * 中文说明：单 SQL 片段最大字节数（UTF-8）；超过后直接拒绝，不进入词法分析。
     * 设计目标：MB 级脚本的预算内可预测拒绝，默认 512KB。
     */
    public static final int MAX_FRAGMENT_BYTES = 512 * 1024;

    /**
     * 中文说明：批量请求条数上界；超过直接返回 SIZE_REJECTED。
     * 用于保护批量接口，防止单次请求过载。
     */
    public static final int MAX_BATCH_ITEMS = 16;

    /**
     * 中文说明：默认缩进宽度（空格数）。
     */
    public static final int DEFAULT_INDENT_WIDTH = 4;

    /**
     * 中文说明：Spark SQL 方言版本号，仅支持 V1，运行时不可变。
     */
    public static final String DIALECT_VERSION = "spark-sql-dialect-v1.0.0";

    /**
     * 中文说明：反引号标识符最大长度；防止超长标识符导致内存问题。
     */
    public static final int MAX_IDENTIFIER_LENGTH = 256;

    /**
     * 中文说明：单条 CTE 链最大长度；超过产生警告但不拒绝。
     */
    public static final int MAX_CTE_CHAIN_LENGTH = 64;

    private SparkSqlFmtLimits() {
    }
}
