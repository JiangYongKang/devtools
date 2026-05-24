package com.devtools.nosqlfmt;

/**
 * NoSQL 查询 DSL 格式化锁定上界与方言子集常量。
 * 所有数值由 DOC 声明为只读发布，禁止在运行时通过配置修改。
 *
 * 与任务 019 YAML/JSON 互转、185 Mongo 聚合管道的上界无复写关系：
 * - 019 最大转换深度 64；本任务最大嵌套深度 32，语义正交。
 * - 185 最大 pipeline stage 数 128；本任务最大键数 1024，数值不共享。
 */
public final class NoSqlFmtLimits {

    /** 中文说明：单查询最大嵌套深度；超过后格式化阶段拒绝，避免栈递归。 */
    public static final int MAX_NESTING_DEPTH = 32;

    /** 中文说明：单文档内所有键总数的上界，用于防恶意展开。 */
    public static final int MAX_KEYS_PER_DOCUMENT = 1024;

    /** 中文说明：单文档最大字节数；超过直接返回 SIZE_REJECTED。 */
    public static final int MAX_DOCUMENT_BYTES = 1024 * 1024;

    /** 中文说明：批量请求条数上界；超过直接返回 SIZE_REJECTED。 */
    public static final int MAX_BATCH_ITEMS = 32;

    /** 中文说明：默认缩进空格数；调用方可通过请求覆盖。 */
    public static final int DEFAULT_INDENT_SPACES = 2;

    /** 中文说明：DSL 子集版本号，用于发布闸门审计对齐。 */
    public static final String DSL_VERSION = "nosql-dsl-v1.0.0";

    /** 中文说明：运算符表版本号，用于未知运算符警告对齐。 */
    public static final String OPERATOR_TABLE_VERSION = "operator-table-v1.0.0";

    private NoSqlFmtLimits() {
    }
}
