package com.devtools.sqlparam;

/**
 * SQL 参数化识别任务的固定上界与版本配置。
 * 所有边界值在此单源定义，禁止在解析器/服务/Controller 中硬编码第二套。
 * 与任务 018 SQL 排版职责差异：本任务仅分析 WHERE 子句，不做任何改写。
 */
public final class SqlParamLimits {

    private SqlParamLimits() {}

    /** 方言版本标识，用于结果确定性排序与回归比对。 */
    public static final String DIALECT_VERSION = "SQLPARAM_1.0.0";

    /** 字符串转义规则版本：ANSI 单引号转义（'' 表示单引号），无反斜杠转义。 */
    public static final String ESCAPE_RULE_VERSION = "ANSI_SINGLE_QUOTE_V1";

    /** 单条语句最大字节数（UTF-8），超过拒绝。 */
    public static final int MAX_STATEMENT_BYTES = 64 * 1024;

    /** WHERE 子句内括号嵌套最大深度，超过报 DEPTH_EXCEEDED。 */
    public static final int MAX_NESTING_DEPTH = 16;

    /** 批量请求最大条数，超过拒绝。 */
    public static final int MAX_BATCH_ITEMS = 100;

    /** 是否解析子查询（含 EXISTS/IN 子句）内的 WHERE：true 表示递归解析。 */
    public static final boolean PARSE_SUBQUERY_WHERE = true;

    /** 字面量掩码长度：显示首尾各 3 字符，中间用 *** 替代。 */
    public static final int MASK_REVEAL_CHARS = 3;
}
