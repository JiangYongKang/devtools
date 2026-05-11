package com.devtools.sqlbeauty.test;

import com.devtools.sqlbeauty.SqlBeautyException;
import com.devtools.sqlbeauty.SqlBeautyRequest;
import com.devtools.sqlbeauty.SqlBeautyResult;
import com.devtools.sqlbeauty.SqlBeautyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SqlBeautyServiceTest {

    private SqlBeautyService service;

    @BeforeEach
    void setUp() {
        service = new SqlBeautyService();
    }

    @Test
    void testMultiStatementFormattingAndHighlight() {
        String input = "SELECT id,name,email FROM users WHERE id>5 AND status='active' ORDER BY created_at DESC; INSERT INTO logs(action,user_id,created_at)VALUES('login',1,NOW());";

        SqlBeautyRequest request = new SqlBeautyRequest(
                input,
                SqlBeautyRequest.Dialect.ANSI,
                SqlBeautyRequest.KeywordCase.UPPER,
                SqlBeautyRequest.IndentType.SPACE,
                4,
                SqlBeautyRequest.LineBreakStyle.LF,
                SqlBeautyRequest.CommentPolicy.KEEP,
                true,
                1024,
                32
        );

        SqlBeautyResult result = service.format(request);

        assertNotNull(result);
        assertNotNull(result.formattedSql());
        assertTrue(result.formattedSql().length() > input.length());
        assertEquals(2, result.statementCount());
        assertTrue(result.formattedSql().contains("SELECT"));
        assertTrue(result.formattedSql().contains("FROM"));
        assertTrue(result.formattedSql().contains("WHERE"));
        assertTrue(result.formattedSql().contains("ORDER"));
        assertTrue(result.formattedSql().contains("BY"));
        assertTrue(result.formattedSql().contains("INSERT"));
        assertTrue(result.formattedSql().contains("INTO"));
        assertTrue(result.formattedSql().contains("VALUES"));

        assertNotNull(result.highlights());
        assertFalse(result.highlights().isEmpty());

        boolean foundKeyword = false;
        boolean foundString = false;
        boolean foundNumber = false;
        for (SqlBeautyResult.HighlightSpan span : result.highlights()) {
            if (span.type() == SqlBeautyResult.TokenType.KEYWORD) {
                foundKeyword = true;
            }
            if (span.type() == SqlBeautyResult.TokenType.STRING) {
                foundString = true;
            }
            if (span.type() == SqlBeautyResult.TokenType.NUMBER) {
                foundNumber = true;
            }
        }
        assertTrue(foundKeyword, "Should find keyword highlights");
        assertTrue(foundString, "Should find string highlights");
        assertTrue(foundNumber, "Should find number highlights");
    }

    @Test
    void testKeywordCaseAndCommentPolicy() {
        String input = "-- this is a comment\nselect * from /* block comment */ orders where total > 100";

        SqlBeautyRequest requestKeepComments = new SqlBeautyRequest(
                input,
                SqlBeautyRequest.Dialect.ANSI,
                SqlBeautyRequest.KeywordCase.LOWER,
                SqlBeautyRequest.IndentType.SPACE,
                2,
                SqlBeautyRequest.LineBreakStyle.LF,
                SqlBeautyRequest.CommentPolicy.KEEP,
                false,
                1024,
                32
        );
        SqlBeautyResult resultKeep = service.format(requestKeepComments);
        assertTrue(resultKeep.formattedSql().contains("--") || resultKeep.formattedSql().contains("/*"), "Should keep comments");
        assertTrue(resultKeep.formattedSql().contains("select"), "Should use lowercase keywords");
        assertTrue(resultKeep.formattedSql().contains("from"), "Should use lowercase keywords");
        assertTrue(resultKeep.formattedSql().contains("where"), "Should use lowercase keywords");

        SqlBeautyRequest requestRemoveComments = new SqlBeautyRequest(
                input,
                SqlBeautyRequest.Dialect.ANSI,
                SqlBeautyRequest.KeywordCase.UPPER,
                SqlBeautyRequest.IndentType.SPACE,
                2,
                SqlBeautyRequest.LineBreakStyle.LF,
                SqlBeautyRequest.CommentPolicy.REMOVE,
                false,
                1024,
                32
        );
        SqlBeautyResult resultRemove = service.format(requestRemoveComments);
        assertFalse(resultRemove.formattedSql().contains("--"), "Should remove line comments");
        assertFalse(resultRemove.formattedSql().contains("/*"), "Should remove block comments");
        assertTrue(resultRemove.formattedSql().contains("SELECT"), "Should use uppercase keywords");
    }

    @Test
    void testErrorConditions() {
        SqlBeautyRequest nullRequest = new SqlBeautyRequest(
                null,
                null, null, null, null, null, null, null, null, null
        );
        SqlBeautyException e1 = assertThrows(SqlBeautyException.class, () -> service.format(nullRequest));
        assertEquals("NULL_INPUT", e1.getErrorCode());

        SqlBeautyRequest emptyRequest = new SqlBeautyRequest(
                "   \n\t  ",
                null, null, null, null, null, null, null, null, null
        );
        SqlBeautyException e2 = assertThrows(SqlBeautyException.class, () -> service.format(emptyRequest));
        assertEquals("EMPTY_INPUT", e2.getErrorCode());

        SqlBeautyRequest invalidIndent = new SqlBeautyRequest(
                "SELECT 1",
                null, null, null, 0, null, null, null, null, null
        );
        SqlBeautyException e3 = assertThrows(SqlBeautyException.class, () -> service.format(invalidIndent));
        assertEquals("INVALID_INDENT", e3.getErrorCode());

        StringBuilder largeSql = new StringBuilder();
        for (int i = 0; i < 2000; i++) {
            largeSql.append("SELECT 1; ");
        }
        SqlBeautyRequest tooLarge = new SqlBeautyRequest(
                largeSql.toString(),
                null, null, null, null, null, null, null, 1, null
        );
        SqlBeautyException e4 = assertThrows(SqlBeautyException.class, () -> service.format(tooLarge));
        assertEquals("INPUT_TOO_LARGE", e4.getErrorCode());

        StringBuilder deepNesting = new StringBuilder("SELECT ");
        for (int i = 0; i < 50; i++) {
            deepNesting.append("(");
        }
        deepNesting.append("1");
        for (int i = 0; i < 50; i++) {
            deepNesting.append(")");
        }
        SqlBeautyRequest tooDeep = new SqlBeautyRequest(
                deepNesting.toString(),
                null, null, null, null, null, null, null, null, 10
        );
        SqlBeautyException e5 = assertThrows(SqlBeautyException.class, () -> service.format(tooDeep));
        assertEquals("NESTING_TOO_DEEP", e5.getErrorCode());

        SqlBeautyRequest unterminated = new SqlBeautyRequest(
                "SELECT /* this comment never ends ",
                null, null, null, null, null, null, null, null, null
        );
        SqlBeautyException e6 = assertThrows(SqlBeautyException.class, () -> service.format(unterminated));
        assertEquals("TRUNCATED_INPUT", e6.getErrorCode());
    }

    @Test
    void testBoundaryCases() {
        String singleToken = "SELECT";
        SqlBeautyRequest req1 = new SqlBeautyRequest(
                singleToken,
                SqlBeautyRequest.Dialect.ANSI,
                SqlBeautyRequest.KeywordCase.UPPER,
                SqlBeautyRequest.IndentType.SPACE,
                4,
                SqlBeautyRequest.LineBreakStyle.LF,
                SqlBeautyRequest.CommentPolicy.KEEP,
                true,
                1024,
                32
        );
        SqlBeautyResult r1 = service.format(req1);
        assertEquals("SELECT", r1.formattedSql());
        assertEquals(1, r1.statementCount());

        String quotedString = "SELECT 'it''s a test' AS message";
        SqlBeautyRequest req2 = new SqlBeautyRequest(
                quotedString,
                SqlBeautyRequest.Dialect.ANSI,
                SqlBeautyRequest.KeywordCase.UPPER,
                SqlBeautyRequest.IndentType.SPACE,
                4,
                SqlBeautyRequest.LineBreakStyle.LF,
                SqlBeautyRequest.CommentPolicy.KEEP,
                true,
                1024,
                32
        );
        SqlBeautyResult r2 = service.format(req2);
        assertTrue(r2.formattedSql().contains("'it''s a test'"), "Should preserve escaped quotes");

        String doubleQuoted = "SELECT \"column with spaces\" FROM \"my table\"";
        SqlBeautyRequest req3 = new SqlBeautyRequest(
                doubleQuoted,
                SqlBeautyRequest.Dialect.ANSI,
                SqlBeautyRequest.KeywordCase.UPPER,
                SqlBeautyRequest.IndentType.SPACE,
                4,
                SqlBeautyRequest.LineBreakStyle.LF,
                SqlBeautyRequest.CommentPolicy.KEEP,
                true,
                1024,
                32
        );
        SqlBeautyResult r3 = service.format(req3);
        assertTrue(r3.formattedSql().contains("\"column with spaces\""), "Should preserve double quoted identifiers");
        assertTrue(r3.formattedSql().contains("\"my table\""), "Should preserve double quoted identifiers");

        String backticks = "SELECT `id`, `name` FROM `users`";
        SqlBeautyRequest req4 = new SqlBeautyRequest(
                backticks,
                SqlBeautyRequest.Dialect.MYSQL,
                SqlBeautyRequest.KeywordCase.UPPER,
                SqlBeautyRequest.IndentType.SPACE,
                4,
                SqlBeautyRequest.LineBreakStyle.LF,
                SqlBeautyRequest.CommentPolicy.KEEP,
                true,
                1024,
                32
        );
        SqlBeautyResult r4 = service.format(req4);
        assertTrue(r4.formattedSql().contains("`id`"), "Should preserve backtick quoted identifiers");

        String numbers = "SELECT 123, 45.67, 0xFF, 1e3, -100";
        SqlBeautyRequest req5 = new SqlBeautyRequest(
                numbers,
                SqlBeautyRequest.Dialect.ANSI,
                SqlBeautyRequest.KeywordCase.UPPER,
                SqlBeautyRequest.IndentType.SPACE,
                4,
                SqlBeautyRequest.LineBreakStyle.LF,
                SqlBeautyRequest.CommentPolicy.KEEP,
                true,
                1024,
                32
        );
        SqlBeautyResult r5 = service.format(req5);
        assertTrue(r5.formattedSql().contains("123"), "Should preserve integer literal");
        assertTrue(r5.formattedSql().contains("45.67"), "Should preserve decimal literal");
        assertTrue(r5.formattedSql().contains("0xFF"), "Should preserve hex literal");
        assertTrue(r5.formattedSql().contains("1e3"), "Should preserve scientific notation");
        assertTrue(r5.formattedSql().contains("-100"), "Should preserve negative number");

        String operators = "SELECT a+b, c-d, e*f, g/h, i%j, k=l, m<>n, o>=p, q<=r, s>t, u<v";
        SqlBeautyRequest req6 = new SqlBeautyRequest(
                operators,
                SqlBeautyRequest.Dialect.ANSI,
                SqlBeautyRequest.KeywordCase.UPPER,
                SqlBeautyRequest.IndentType.SPACE,
                4,
                SqlBeautyRequest.LineBreakStyle.LF,
                SqlBeautyRequest.CommentPolicy.KEEP,
                true,
                1024,
                32
        );
        SqlBeautyResult r6 = service.format(req6);
        assertTrue(r6.formattedSql().contains(" + "), "Should format + operator with spaces");
        assertTrue(r6.formattedSql().contains(" - "), "Should format - operator with spaces");
        assertTrue(r6.formattedSql().contains(" * "), "Should format * operator with spaces");
        assertTrue(r6.formattedSql().contains(" / "), "Should format / operator with spaces");
        assertTrue(r6.formattedSql().contains(" % "), "Should format % operator with spaces");
        assertTrue(r6.formattedSql().contains(" = "), "Should format = operator with spaces");

        String preserveCase = "sElEcT * FrOm tAbLe";
        SqlBeautyRequest req8 = new SqlBeautyRequest(
                preserveCase,
                SqlBeautyRequest.Dialect.ANSI,
                SqlBeautyRequest.KeywordCase.PRESERVE,
                SqlBeautyRequest.IndentType.SPACE,
                4,
                SqlBeautyRequest.LineBreakStyle.LF,
                SqlBeautyRequest.CommentPolicy.KEEP,
                true,
                1024,
                32
        );
        SqlBeautyResult r8 = service.format(req8);
        assertTrue(r8.formattedSql().contains("sElEcT"), "Should preserve keyword case");
        assertTrue(r8.formattedSql().contains("FrOm"), "Should preserve keyword case");
    }

    @Test
    void testSpecialCommentPolicies() {
        String input = "-- line comment\nSELECT 1 /* block comment */";

        SqlBeautyRequest reqRemoveLine = new SqlBeautyRequest(
                input,
                SqlBeautyRequest.Dialect.ANSI,
                SqlBeautyRequest.KeywordCase.UPPER,
                SqlBeautyRequest.IndentType.SPACE,
                4,
                SqlBeautyRequest.LineBreakStyle.LF,
                SqlBeautyRequest.CommentPolicy.REMOVE_LINE,
                false,
                1024,
                32
        );
        SqlBeautyResult r1 = service.format(reqRemoveLine);
        assertFalse(r1.formattedSql().contains("--"), "Should remove line comments");
        assertTrue(r1.formattedSql().contains("/*"), "Should keep block comments");

        SqlBeautyRequest reqRemoveBlock = new SqlBeautyRequest(
                input,
                SqlBeautyRequest.Dialect.ANSI,
                SqlBeautyRequest.KeywordCase.UPPER,
                SqlBeautyRequest.IndentType.SPACE,
                4,
                SqlBeautyRequest.LineBreakStyle.LF,
                SqlBeautyRequest.CommentPolicy.REMOVE_BLOCK,
                false,
                1024,
                32
        );
        SqlBeautyResult r2 = service.format(reqRemoveBlock);
        assertTrue(r2.formattedSql().contains("--"), "Should keep line comments");
        assertFalse(r2.formattedSql().contains("/*"), "Should remove block comments");
    }

    @Test
    void testDialectSpecificKeywords() {
        String mysqlSpecific = "SELECT * FROM t LIMIT 10";
        SqlBeautyRequest reqMysql = new SqlBeautyRequest(
                mysqlSpecific,
                SqlBeautyRequest.Dialect.MYSQL,
                SqlBeautyRequest.KeywordCase.UPPER,
                SqlBeautyRequest.IndentType.SPACE,
                4,
                SqlBeautyRequest.LineBreakStyle.LF,
                SqlBeautyRequest.CommentPolicy.KEEP,
                true,
                1024,
                32
        );
        SqlBeautyResult r1 = service.format(reqMysql);
        assertTrue(r1.formattedSql().contains("LIMIT"), "Should format MySQL LIMIT keyword");

        String pgSpecific = "INSERT INTO t VALUES (1) RETURNING id";
        SqlBeautyRequest reqPg = new SqlBeautyRequest(
                pgSpecific,
                SqlBeautyRequest.Dialect.POSTGRESQL,
                SqlBeautyRequest.KeywordCase.UPPER,
                SqlBeautyRequest.IndentType.SPACE,
                4,
                SqlBeautyRequest.LineBreakStyle.LF,
                SqlBeautyRequest.CommentPolicy.KEEP,
                true,
                1024,
                32
        );
        SqlBeautyResult r2 = service.format(reqPg);
        assertTrue(r2.formattedSql().contains("RETURNING"), "Should format PostgreSQL RETURNING keyword");

        String sqlServerSpecific = "SELECT TOP 10 * FROM t";
        SqlBeautyRequest reqSqlServer = new SqlBeautyRequest(
                sqlServerSpecific,
                SqlBeautyRequest.Dialect.SQLSERVER,
                SqlBeautyRequest.KeywordCase.UPPER,
                SqlBeautyRequest.IndentType.SPACE,
                4,
                SqlBeautyRequest.LineBreakStyle.LF,
                SqlBeautyRequest.CommentPolicy.KEEP,
                true,
                1024,
                32
        );
        SqlBeautyResult r3 = service.format(reqSqlServer);
        assertTrue(r3.formattedSql().contains("TOP"), "Should format SQL Server TOP keyword");

        String oracleSpecific = "SELECT ROWNUM, * FROM t";
        SqlBeautyRequest reqOracle = new SqlBeautyRequest(
                oracleSpecific,
                SqlBeautyRequest.Dialect.ORACLE,
                SqlBeautyRequest.KeywordCase.UPPER,
                SqlBeautyRequest.IndentType.SPACE,
                4,
                SqlBeautyRequest.LineBreakStyle.LF,
                SqlBeautyRequest.CommentPolicy.KEEP,
                true,
                1024,
                32
        );
        SqlBeautyResult r4 = service.format(reqOracle);
        assertTrue(r4.formattedSql().contains("ROWNUM"), "Should format Oracle ROWNUM keyword");
    }
}
