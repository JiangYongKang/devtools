package com.devtools.sqlparam.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.sqlparam.SqlParamApiRequest;
import com.devtools.sqlparam.SqlParamApiResponse;
import com.devtools.sqlparam.SqlParamException;
import com.devtools.sqlparam.SqlParamService;

/**
 * SQL 参数化识别服务核心单测。
 * 覆盖：?/:name/@p 占位识别、重复字面量 witness、拼接警告、
 *       字符串内 AND 排除、深度超限、批量部分失败。
 * 禁止使用 @DisplayName。
 * 与任务 018 SQL 排版职责差异在注释中重申，不得跨包调用。
 */
class SqlParamServiceTest {

    private final SqlParamService service = new SqlParamService();

    /** 中文说明：JDBC ? 占位符识别，ANSI 方言下无 mismatch 标记。 */
    @Test
    void testQmarkPlaceholderRecognized() {
        String sql = "SELECT * FROM users WHERE id = ? AND status = ?";
        SqlParamService.AnalysisResult r = service.analyze(sql, "ANSI", null);
        assertTrue(r.success());
        assertEquals(1, r.whereClauseCount());
        assertEquals(2, r.totalPlaceholderCount());
        assertEquals("HIGH", r.confidence());
        SqlParamApiResponse.PlaceholderInfo ph = r.whereClauses().get(0).placeholders().get(0);
        assertEquals("QMARK", ph.style());
        assertFalse(ph.dialectMismatch());
    }

    /** 中文说明：PostgreSQL :name 占位符识别，在 ANSI 方言下触发 mismatch。 */
    @Test
    void testColonPlaceholderWithMismatch() {
        String sql = "SELECT * FROM users WHERE id = :userId AND name = :userName";
        SqlParamService.AnalysisResult r = service.analyze(sql, "ANSI", null);
        assertEquals(2, r.totalPlaceholderCount());
        SqlParamApiResponse.PlaceholderInfo ph = r.whereClauses().get(0).placeholders().get(0);
        assertEquals("COLON", ph.style());
        assertTrue(ph.dialectMismatch());
        assertEquals("userId", ph.name());
    }

    /** 中文说明：SQL Server @p 占位符识别，SQLSERVER 方言下无 mismatch。 */
    @Test
    void testAtSignPlaceholderRecognized() {
        String sql = "SELECT * FROM users WHERE id = @p1 AND status = @p2";
        SqlParamService.AnalysisResult r = service.analyze(sql, "SQLSERVER", null);
        assertEquals(2, r.totalPlaceholderCount());
        SqlParamApiResponse.PlaceholderInfo ph = r.whereClauses().get(0).placeholders().get(0);
        assertEquals("AT_SIGN", ph.style());
        assertFalse(ph.dialectMismatch());
        assertEquals("p1", ph.name());
    }

    /** 中文说明：重复字符串字面量识别，生成 witness 记录。 */
    @Test
    void testDuplicateLiteralWitness() {
        String sql = "SELECT * FROM users WHERE status = 'active' AND created_by = 'active'";
        SqlParamService.AnalysisResult r = service.analyze(sql, "ANSI", null);
        assertEquals(2, r.totalLiteralCount());
        List<SqlParamApiResponse.DuplicateWitness> dups = r.whereClauses().get(0).duplicates();
        assertEquals(1, dups.size());
        assertEquals("STRING", dups.get(0).literalType());
        assertEquals(2, dups.get(0).occurrenceCount());
        assertEquals(2, dups.get(0).indexes().size());
    }

    /** 中文说明：字符串转义处理——ANSI '' 转义不被误认为字符串结束。 */
    @Test
    void testStringEscapeHandling() {
        String sql = "SELECT * FROM users WHERE name = 'O''Neil' AND note = 'it''s ok'";
        SqlParamService.AnalysisResult r = service.analyze(sql, "ANSI", null);
        assertEquals(2, r.totalLiteralCount());
        String masked = r.whereClauses().get(0).literals().get(0).maskedValue();
        assertTrue(masked.startsWith("'O"));
        assertTrue(masked.endsWith("il'"));
    }

    /** 中文说明：字符串内的伪 AND 静默忽略，不计为谓词边界。 */
    @Test
    void testStringPseudoAndIgnored() {
        String sql = "SELECT * FROM users WHERE note = 'foo AND bar' AND id = 1";
        SqlParamService.AnalysisResult r = service.analyze(sql, "ANSI", null);
        assertEquals(1, r.whereClauseCount());
        assertEquals(2, r.totalLiteralCount());
    }

    /** 中文说明：占位符混用触发 PLACEHOLDER_MIX ERROR 警告。 */
    @Test
    void testPlaceholderMixDetected() {
        String sql = "SELECT * FROM users WHERE id = ? AND name = :name";
        SqlParamService.AnalysisResult r = service.analyze(sql, "ANSI", null);
        assertFalse(r.success());
        assertTrue(r.warnings().stream()
                .anyMatch(w -> "PLACEHOLDER_MIX".equals(w.code())));
        assertTrue(r.warnings().stream()
                .anyMatch(w -> "ERROR".equals(w.severity())));
    }

    /** 中文说明：子查询内 WHERE 解析。 */
    @Test
    void testSubqueryWhereParsed() {
        String sql = "SELECT * FROM users WHERE id IN (SELECT user_id FROM orders WHERE total > 100)";
        SqlParamService.AnalysisResult r = service.analyze(sql, "ANSI", true);
        assertEquals(2, r.whereClauseCount());
    }

    /** 中文说明：子查询内 WHERE 不解析（开关关闭）。 */
    @Test
    void testSubqueryWhereSkipped() {
        String sql = "SELECT * FROM users WHERE id IN (SELECT user_id FROM orders WHERE total > 100)";
        SqlParamService.AnalysisResult r = service.analyze(sql, "ANSI", false);
        assertEquals(1, r.whereClauseCount());
    }

    /** 中文说明：注释内的 WHERE 关键字静默忽略。 */
    @Test
    void testCommentWhereIgnored() {
        String sql = "SELECT * FROM users -- WHERE this is comment\nWHERE id = 1";
        SqlParamService.AnalysisResult r = service.analyze(sql, "ANSI", null);
        assertEquals(1, r.whereClauseCount());
    }

    /** 中文说明：空输入抛 EMPTY_INPUT。 */
    @Test
    void testEmptyInputRejected() {
        assertThrows(SqlParamException.class,
                () -> service.analyze("   ", "ANSI", null));
    }

    /** 中文说明：null 输入抛 NULL_INPUT。 */
    @Test
    void testNullInputRejected() {
        assertThrows(SqlParamException.class,
                () -> service.analyze(null, "ANSI", null));
    }

    /** 中文说明：不支持方言抛 DIALECT_NOT_SUPPORTED。 */
    @Test
    void testUnsupportedDialectRejected() {
        assertThrows(SqlParamException.class,
                () -> service.analyze("SELECT 1", "SQLITE", null));
    }

    /** 中文说明：嵌套深度超限抛 DEPTH_EXCEEDED。 */
    @Test
    void testDepthExceededRejected() {
        StringBuilder sb = new StringBuilder("SELECT * FROM t WHERE ");
        for (int i = 0; i < 20; i++) {
            sb.append("(");
        }
        sb.append("1=1");
        for (int i = 0; i < 20; i++) {
            sb.append(")");
        }
        assertThrows(SqlParamException.class,
                () -> service.analyze(sb.toString(), "ANSI", null));
    }

    /** 中文说明：未闭合字符串抛 TRUNCATED_STRING。 */
    @Test
    void testTruncatedStringRejected() {
        String sql = "SELECT * FROM users WHERE name = 'unterminated";
        assertThrows(SqlParamException.class,
                () -> service.analyze(sql, "ANSI", null));
    }

    /** 中文说明：EXEC 动态 SQL 模式检测，置信度降为 LOW。 */
    @Test
    void testExecDynamicSqlLowConfidence() {
        String sql = "EXEC sp_executesql N'SELECT * FROM users WHERE id = ' + @id";
        SqlParamService.AnalysisResult r = service.analyze(sql, "SQLSERVER", null);
        assertEquals("LOW", r.confidence());
        assertTrue(r.warnings().stream()
                .anyMatch(w -> "DYNAMIC_SQL_EXEC".equals(w.code())));
    }

    /** 中文说明：字符串拼接模式检测，触发 STRING_CONCAT 警告。 */
    @Test
    void testStringConcatWarning() {
        String sql = "SELECT * FROM users WHERE name = 'foo' + @var";
        SqlParamService.AnalysisResult r = service.analyze(sql, "SQLSERVER", null);
        assertTrue(r.warnings().stream()
                .anyMatch(w -> "STRING_CONCAT".equals(w.code())));
    }

    /** 中文说明：批量部分失败——一条成功一条失败。 */
    @Test
    void testBatchPartialFailure() {
        List<SqlParamApiRequest> items = List.of(
                new SqlParamApiRequest("SELECT * FROM users WHERE id = ?", "ANSI", null),
                new SqlParamApiRequest(null, "ANSI", null),
                new SqlParamApiRequest("SELECT * FROM orders WHERE status = 1", "ANSI", null));
        SqlParamService.BatchResult br = service.analyzeBatch(items);
        assertNotNull(br.results().get(0));
        assertNull(br.results().get(1));
        assertNotNull(br.results().get(2));
        assertEquals(1, br.partialFailures().size());
        assertEquals(1, br.partialFailures().get(0).index());
    }

    /** 中文说明：批量条数超限抛 BATCH_TOO_LARGE。 */
    @Test
    void testBatchTooLargeRejected() {
        List<SqlParamApiRequest> items = new ArrayList<>();
        for (int i = 0; i < 101; i++) {
            items.add(new SqlParamApiRequest("SELECT 1", "ANSI", null));
        }
        assertThrows(SqlParamException.class,
                () -> service.analyzeBatch(items));
    }

    /** 中文说明：数字字面量识别与掩码。 */
    @Test
    void testNumericLiteralRecognized() {
        String sql = "SELECT * FROM users WHERE age > 25 AND score = 99.5";
        SqlParamService.AnalysisResult r = service.analyze(sql, "ANSI", null);
        assertEquals(2, r.totalLiteralCount());
        assertEquals("NUMBER", r.whereClauses().get(0).literals().get(0).literalType());
    }

    /** 中文说明：字面量掩码规则验证。 */
    @Test
    void testLiteralMaskingRule() {
        String sql = "SELECT * FROM users WHERE secret = 'abcdefghij'";
        SqlParamService.AnalysisResult r = service.analyze(sql, "ANSI", null);
        String masked = r.whereClauses().get(0).literals().get(0).maskedValue();
        assertTrue(masked.contains("***"));
        assertTrue(masked.startsWith("'ab"));
        assertTrue(masked.endsWith("ij'"));
    }
}
