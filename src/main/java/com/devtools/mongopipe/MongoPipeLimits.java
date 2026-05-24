package com.devtools.mongopipe;

/**
 * MongoDB 聚合管道分析锁定上界与常量表。
 * 所有数值由 DOC 声明为只读发布，禁止在运行时通过配置修改。
 *
 * 与任务 183 NoSQL 排版的上界无复写关系：
 * - 183 最大嵌套深度 64；本任务字段路径解析深度 16，语义正交。
 * - 183 最大键数 8192；本任务最大 stage 数 64，数值不共享。
 *
 * 与任务 079 全文检索的差异：079 使用 query 字符串，本任务使用 pipeline 数组。
 */
public final class MongoPipeLimits {

    /** 中文说明：单条 pipeline 最大 stage 数；超过后解析阶段拒绝，不进入引用检测。 */
    public static final int MAX_STAGES_PER_PIPELINE = 64;

    /** 中文说明：单 stage JSON 最大字节数；超过后截断并标记 TRUNCATED，防恶意输入。 */
    public static final int MAX_STAGE_BYTES = 16384;

    /** 中文说明：批量 pipeline 条数上界；超过直接返回 SIZE_REJECTED。 */
    public static final int MAX_BATCH_ITEMS = 32;

    /** 中文说明：$lookup/$unionWith/$facet 等复杂 stage 摘要占位深度；超过时显示 "...". */
    public static final int COMPLEX_STAGE_DEPTH = 3;

    /** 中文说明：字段路径解析深度守卫；如 "a.b.c.d" 超过此深度时截断显示。 */
    public static final int FIELD_PATH_DEPTH = 16;

    /** 中文说明：单条字段路径最大字符数；用于摘要显示截断。 */
    public static final int MAX_FIELD_PATH_CHARS = 128;

    /** 中文说明：Stage 支持表版本号，用于发布闸门审计对齐，锁定后不可变。 */
    public static final String STAGE_TABLE_VERSION = "mongodb-stage-table-v1.0.0";

    /** 中文说明：摘要协议版本号，与任务 183 排版版本语义独立。 */
    public static final String SUMMARY_VERSION = "mongopipe-summary-v1.0.0";

    private MongoPipeLimits() {
    }
}
