package com.devtools.crudaudit;

/**
 * 字段覆盖顺序：审计配置常量类，定义所有边界值。
 * 浅拷贝与深路径写入：所有常量为基本类型或不可变字符串。
 * 时钟单调与最坏情况：O(1) 类加载初始化。
 * 线程安全：常量类，无可变状态，天然线程安全。
 * 只读策略快照：所有配置为 static final，运行时不可变。
 */
public final class AuditConfig {

    public static final long MAX_BATCH_SIZE = 50L;
    public static final int MAX_NESTED_DEPTH = 10;
    public static final int MAX_MAP_KEYS = 1000;
    public static final int MAX_TOTAL_NODES = 10000;
    public static final String VERSION = "1.0.0";
    public static final String DEFAULT_TIMEZONE = "UTC";
    public static final String SYSTEM_IDENTITY = "__SYSTEM__";
    public static final String AUTH_SOURCE_SYSTEM = "SYSTEM";
    public static final String AUTH_SOURCE_USER = "USER";
    public static final String AUTH_SOURCE_ANONYMOUS = "ANONYMOUS";
    public static final String NULL_SEMANTICS = "unset";
    public static final String EMPTY_STRING_SEMANTICS = "explicitly_empty";

    /**
     * 字段覆盖顺序：私有构造函数防止实例化。
     * 浅拷贝与深路径写入：无实例。
     * 时钟单调与最坏情况：O(1)。
     * 线程安全：无需考虑。
     */
    private AuditConfig() {
    }
}
