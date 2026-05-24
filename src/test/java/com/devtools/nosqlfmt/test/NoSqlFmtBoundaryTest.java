package com.devtools.nosqlfmt.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.devtools.nosqlfmt.NoSqlFmtLimits;
import com.devtools.nosqlfmt.NoSqlOperatorTable;

/**
 * NoSQL 查询 DSL 格式化边界单测。
 * 覆盖：运算符表边界、限制常量、输出稳定性。
 * 禁止使用 @DisplayName。
 * 与任务 019 YAML/JSON 互转、185 Mongo 聚合管道差异在注释中重申，不得跨包调用。
 */
class NoSqlFmtBoundaryTest {

    /** 中文说明：支持的运算符应被识别为合法。 */
    @Test
    void testSupportedOperators() {
        assertTrue(NoSqlOperatorTable.isSupported("$eq"));
        assertTrue(NoSqlOperatorTable.isSupported("$gt"));
        assertTrue(NoSqlOperatorTable.isSupported("$in"));
        assertTrue(NoSqlOperatorTable.isSupported("$and"));
        assertTrue(NoSqlOperatorTable.isSupported("$regex"));
        assertTrue(NoSqlOperatorTable.isSupported("$set"));
    }

    /** 中文说明：未知运算符应被识别为不支持。 */
    @Test
    void testUnknownOperators() {
        assertFalse(NoSqlOperatorTable.isSupported("$unknown"));
        assertFalse(NoSqlOperatorTable.isSupported("$customOp"));
        assertFalse(NoSqlOperatorTable.isSupported("$futureOp"));
    }

    /** 中文说明：普通字段名不应被视为运算符。 */
    @Test
    void testNonOperatorKeys() {
        assertFalse(NoSqlOperatorTable.isOperatorKey("status"));
        assertFalse(NoSqlOperatorTable.isOperatorKey("fieldName"));
        assertFalse(NoSqlOperatorTable.isOperatorKey("123"));
        assertTrue(NoSqlOperatorTable.isOperatorKey("$eq"));
    }

    /** 中文说明：限制常量不应为零或负值。 */
    @Test
    void testLimitsPositive() {
        assertTrue(NoSqlFmtLimits.MAX_NESTING_DEPTH > 0);
        assertTrue(NoSqlFmtLimits.MAX_KEYS_PER_DOCUMENT > 0);
        assertTrue(NoSqlFmtLimits.MAX_DOCUMENT_BYTES > 0);
        assertTrue(NoSqlFmtLimits.MAX_BATCH_ITEMS > 0);
        assertTrue(NoSqlFmtLimits.DEFAULT_INDENT_SPACES > 0);
    }

    /** 中文说明：版本号格式应符合预期。 */
    @Test
    void testVersionFormat() {
        assertTrue(NoSqlFmtLimits.DSL_VERSION.startsWith("nosql-dsl-v"));
        assertTrue(NoSqlFmtLimits.OPERATOR_TABLE_VERSION.startsWith("operator-table-v"));
    }

    /** 中文说明：null 输入不应抛出 NPE。 */
    @Test
    void testNullInputsSafe() {
        assertFalse(NoSqlOperatorTable.isSupported(null));
        assertFalse(NoSqlOperatorTable.isOperatorKey(null));
    }
}
