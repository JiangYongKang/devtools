package com.devtools.esdsl;

/**
 * Elasticsearch Query DSL 摘要锁定上界与方言子集常量。
 * 所有数值由 DOC 声明为只读发布，禁止在运行时通过配置修改。
 *
 * 与任务 079 全文检索构造助手、183 NoSQL 排版的差异：
 * - 079 专注约束树构造与序列化，本任务专注 DSL 摘要与风险检测，职责正交。
 * - 183 专注 NoSQL 文档排版，本任务专注 Elasticsearch DSL 静态分析，无命名空间复用。
 * - 三包禁止跨包复写字段命名空间与错误码含义。
 */
public final class EsDslLimits {

    /** 中文说明：DSL JSON 最大嵌套深度守卫；超过后拒绝，避免栈递归与 DoS。 */
    public static final int MAX_NESTING_DEPTH = 24;

    /** 中文说明：单 DSL 内聚合（aggs）节点总数上界；用于防恶意聚合树爆炸。 */
    public static final int MAX_AGGS_COUNT = 64;

    /** 中文说明：单 DSL JSON 最大字节数；超过直接拒绝，避免大内存占用。 */
    public static final int MAX_DSL_BYTES = 65536;

    /** 中文说明：批量请求条数上界；超过直接返回 SIZE_REJECTED。 */
    public static final int MAX_BATCH_ITEMS = 32;

    /** 中文说明：单 bool 子句最大子句数上界；用于检测 bool 爆炸。 */
    public static final int MAX_BOOL_CLAUSES = 1024;

    /** 中文说明：Deep Pagination 警戒阈值：from+size 超过此值触发 WARNING。 */
    public static final int DEEP_PAGINATION_THRESHOLD = 10000;

    /** 中文说明：DSL 子集版本号，仅支持 ES 7.x/8.x 通用子集，运行时不可变。 */
    public static final String DSL_SUBSET_VERSION = "es-dsl-subset-v7.17";

    /** 中文说明：摘要规则版本号，用于发布闸门审计对齐。 */
    public static final String SUMMARY_RULES_VERSION = "summary-rules-v1.0.0";

    private EsDslLimits() {
    }
}
