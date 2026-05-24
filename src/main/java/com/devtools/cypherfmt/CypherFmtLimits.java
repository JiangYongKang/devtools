package com.devtools.cypherfmt;

/**
 * Cypher 查询排版锁定上界与方言子集常量。
 * 所有数值由 DOC 声明为只读发布，禁止在运行时通过配置修改。
 *
 * 与任务 018 SQL 排版、087 图拓扑排序的上界无复写关系：
 * - 018 单 SQL 最大 64KB，本任务单 Cypher 最大 32KB，语义正交。
 * - 087 最大顶点数 8192，本任务最大嵌套深度 16，数值不共享。
 * - 本服务命名空间 com.devtools.cypherfmt，不读取其他任务包内字段。
 */
public final class CypherFmtLimits {

    /** 中文说明：Cypher 版本子集标识，仅支持 Cypher 4.4 核心子集，运行时不可变。 */
    public static final String CYPHER_DIALECT_VERSION = "cypher-4.4-core-v1.0.0";

    /** 中文说明：pattern 表达式嵌套深度守卫；超过后拒绝，避免栈递归与恶意输入。 */
    public static final int MAX_NESTING_DEPTH = 16;

    /** 中文说明：单查询最大字节数（UTF-8）；超过直接返回 SIZE_REJECTED。 */
    public static final int MAX_QUERY_BYTES = 32 * 1024;

    /** 中文说明：批量请求条数上界；超过直接返回 SIZE_REJECTED。 */
    public static final int MAX_BATCH_ITEMS = 32;

    /** 中文说明：是否保留注释的默认值；调用方选项可覆盖。 */
    public static final boolean DEFAULT_PRESERVE_COMMENTS = false;

    /** 中文说明：参数名掩码策略：MASK 显示 $***，KEEP_FIRST_CHARS 显示首 3 字符后掩码。 */
    public static final String PARAM_MASK_STRATEGY = "KEEP_FIRST_CHARS";

    /** 中文说明：参数名掩码保留首字符数。 */
    public static final int PARAM_MASK_KEEP_CHARS = 3;

    /** 中文说明：子句起始关键字集合（用于分块缩进判定）。 */
    public static final String[] CLAUSE_KEYWORDS = {
            "MATCH", "OPTIONAL", "WHERE", "WITH", "RETURN",
            "CREATE", "MERGE", "SET", "DELETE", "REMOVE",
            "ORDER", "SKIP", "LIMIT", "UNWIND", "CALL",
            "YIELD", "FOREACH", "UNION", "LOAD", "USING"
    };

    private CypherFmtLimits() {
    }
}
