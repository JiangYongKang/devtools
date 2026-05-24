package com.devtools.nosqlfmt;

import java.util.Set;

/**
 * NoSQL 查询 DSL 支持的运算符表。
 * 锁定 MongoDB/Cassandra 等文档型数据库的常用查询运算符子集。
 *
 * 与任务 185 Mongo 聚合管道的差异：
 * - 185 关注 pipeline stage 运算符（$match/$group/$lookup 等）的摘要；
 * - 本任务关注查询运算符（$eq/$gt/$in 等）的识别与警告；
 * - 两包禁止跨包复写运算符表。
 */
public final class NoSqlOperatorTable {

    /**
     * 中文说明：MongoDB 查询运算符白名单。
     * 仅识别以下运算符，不在此列的以 UNKNOWN_OPERATOR 警告。
     */
    private static final Set<String> QUERY_OPERATORS = Set.of(
            "$eq", "$ne", "$gt", "$gte", "$lt", "$lte",
            "$in", "$nin", "$exists", "$type",
            "$and", "$or", "$nor", "$not",
            "$regex", "$options",
            "$all", "$elemMatch", "$size",
            "$mod", "$text", "$where",
            "$geoWithin", "$geoIntersects", "$near", "$nearSphere",
            "$bitsAllClear", "$bitsAllSet", "$bitsAnyClear", "$bitsAnySet",
            "$currentDate", "$inc", "$min", "$max", "$mul", "$rename",
            "$set", "$setOnInsert", "$unset",
            "$addToSet", "$pop", "$pull", "$push", "$pullAll"
    );

    /**
     * 中文说明：Cassandra CQL 运算符白名单。
     * 仅识别以下运算符，不在此列的以 UNKNOWN_OPERATOR 警告。
     */
    private static final Set<String> CQL_OPERATORS = Set.of(
            "=", "!=", "<", "<=", ">", ">=",
            "IN", "CONTAINS", "CONTAINS KEY",
            "AND", "OR", "NOT"
    );

    private NoSqlOperatorTable() {
    }

    /**
     * 中文说明：检查运算符是否在支持的白名单内。
     * 识别边界：以 "$" 开头的键视为 MongoDB 运算符；否则不检查（视为普通字段）。
     *
     * @param operator 运算符名称
     * @return true 表示支持，false 表示未知运算符
     */
    public static boolean isSupported(String operator) {
        if (operator == null) {
            return false;
        }
        if (operator.startsWith("$")) {
            return QUERY_OPERATORS.contains(operator);
        }
        return CQL_OPERATORS.contains(operator.toUpperCase());
    }

    /**
     * 中文说明：检查键是否为运算符（以 "$" 开头）。
     */
    public static boolean isOperatorKey(String key) {
        return key != null && key.startsWith("$");
    }
}
