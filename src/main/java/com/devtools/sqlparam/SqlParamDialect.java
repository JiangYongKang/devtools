package com.devtools.sqlparam;

/**
 * 支持的 SQL 方言子集与占位符规则。
 * 与任务 018 SQL 排版职责差异：本任务不依赖 018 的词法状态机，独立实现字符串/注释扫描。
 * 占位符类型：
 *   - QMARK: JDBC 风格 ?
 *   - COLON: Oracle/PostgreSQL 风格 :name
 *   - AT_SIGN: SQL Server 风格 @p1
 * 混用检测：同一 WHERE 子句中出现多种占位符类型时报 CONFLICT 警告。
 */
public enum SqlParamDialect {

    ANSI("ANSI", PlaceholderStyle.QMARK),
    MYSQL("MySQL", PlaceholderStyle.QMARK),
    POSTGRESQL("PostgreSQL", PlaceholderStyle.COLON),
    ORACLE("Oracle", PlaceholderStyle.COLON),
    SQLSERVER("SQLServer", PlaceholderStyle.AT_SIGN);

    private final String displayName;
    private final PlaceholderStyle defaultStyle;

    SqlParamDialect(String displayName, PlaceholderStyle defaultStyle) {
        this.displayName = displayName;
        this.defaultStyle = defaultStyle;
    }

    public String getDisplayName() {
        return displayName;
    }

    public PlaceholderStyle getDefaultStyle() {
        return defaultStyle;
    }

    /** 占位符风格枚举。 */
    public enum PlaceholderStyle {
        QMARK,    // ?
        COLON,    // :name
        AT_SIGN   // @p1
    }

    /** 按名称解析方言，不区分大小写；不支持时抛异常由上层统一处理。 */
    public static SqlParamDialect parse(String name) {
        if (name == null) {
            return ANSI;
        }
        for (SqlParamDialect d : values()) {
            if (d.name().equalsIgnoreCase(name) || d.displayName.equalsIgnoreCase(name)) {
                return d;
            }
        }
        throw new SqlParamException(
                SqlParamException.ErrorCode.DIALECT_NOT_SUPPORTED,
                "unsupported dialect: " + name,
                "supported dialects: ANSI, MYSQL, POSTGRESQL, ORACLE, SQLSERVER");
    }
}
