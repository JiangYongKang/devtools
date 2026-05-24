package com.devtools.sparksqlfmt.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.devtools.sparksqlfmt.SparkSqlFmtApiRequest;
import com.devtools.sparksqlfmt.SparkSqlFmtException;
import com.devtools.sparksqlfmt.SparkSqlFmtLimits;
import com.devtools.sparksqlfmt.SparkSqlFmtService;

class SparkSqlFmtBoundaryTest {

    private final SparkSqlFmtService service = new SparkSqlFmtService();

    private static final SparkSqlFmtService.FormatOptions DEFAULT_OPTS =
            new SparkSqlFmtService.FormatOptions(
                    SparkSqlFmtApiRequest.KeywordCase.UPPER, 4,
                    SparkSqlFmtApiRequest.CommentPolicy.KEEP, false);

    @Test
    void testUnterminatedString() {
        String sql = "SELECT * FROM users WHERE name = 'unterminated";
        SparkSqlFmtException ex = assertThrows(SparkSqlFmtException.class, () -> {
            service.format(sql, DEFAULT_OPTS);
        });
        assertEquals(SparkSqlFmtException.ErrorCode.UNTERMINATED_STRING, ex.getErrorCode());
    }

    @Test
    void testUnterminatedComment() {
        String sql = "SELECT * FROM users /* this comment never ends";
        SparkSqlFmtException ex = assertThrows(SparkSqlFmtException.class, () -> {
            service.format(sql, DEFAULT_OPTS);
        });
        assertEquals(SparkSqlFmtException.ErrorCode.UNTERMINATED_COMMENT, ex.getErrorCode());
    }

    @Test
    void testUnterminatedBacktick() {
        String sql = "SELECT * FROM `users WHERE id = 1";
        SparkSqlFmtException ex = assertThrows(SparkSqlFmtException.class, () -> {
            service.format(sql, DEFAULT_OPTS);
        });
        assertEquals(SparkSqlFmtException.ErrorCode.UNTERMINATED_BACKTICK, ex.getErrorCode());
    }

    @Test
    void testUnmatchedParenthesis() {
        String sql = "SELECT * FROM users WHERE id = 1))";
        SparkSqlFmtException ex = assertThrows(SparkSqlFmtException.class, () -> {
            service.format(sql, DEFAULT_OPTS);
        });
        assertEquals(SparkSqlFmtException.ErrorCode.UNMATCHED_PAREN, ex.getErrorCode());
    }

    @Test
    void testUnclosedParenthesis() {
        String sql = "SELECT * FROM users WHERE id IN (SELECT id FROM orders";
        SparkSqlFmtException ex = assertThrows(SparkSqlFmtException.class, () -> {
            service.format(sql, DEFAULT_OPTS);
        });
        assertEquals(SparkSqlFmtException.ErrorCode.UNMATCHED_PAREN, ex.getErrorCode());
    }

    @Test
    void testNullInput() {
        SparkSqlFmtException ex = assertThrows(SparkSqlFmtException.class, () -> {
            service.format(null, DEFAULT_OPTS);
        });
        assertEquals(SparkSqlFmtException.ErrorCode.NULL_INPUT, ex.getErrorCode());
    }

    @Test
    void testEmptyInput() {
        SparkSqlFmtException ex = assertThrows(SparkSqlFmtException.class, () -> {
            service.format("   ", DEFAULT_OPTS);
        });
        assertEquals(SparkSqlFmtException.ErrorCode.EMPTY_INPUT, ex.getErrorCode());
    }

    @Test
    void testFragmentTooLarge() {
        StringBuilder sb = new StringBuilder();
        sb.append("SELECT '");
        while (sb.length() < SparkSqlFmtLimits.MAX_FRAGMENT_BYTES + 100) {
            sb.append("x");
        }
        sb.append("'");
        String sql = sb.toString();

        SparkSqlFmtException ex = assertThrows(SparkSqlFmtException.class, () -> {
            service.format(sql, DEFAULT_OPTS);
        });
        assertEquals(SparkSqlFmtException.ErrorCode.FRAGMENT_TOO_LARGE, ex.getErrorCode());
    }

    @Test
    void testInvalidIndentWidth() {
        String sql = "SELECT 1";
        SparkSqlFmtService.FormatOptions opts = new SparkSqlFmtService.FormatOptions(
                SparkSqlFmtApiRequest.KeywordCase.UPPER, 9,
                SparkSqlFmtApiRequest.CommentPolicy.KEEP, false);

        SparkSqlFmtException ex = assertThrows(SparkSqlFmtException.class, () -> {
            service.format(sql, opts);
        });
        assertEquals(SparkSqlFmtException.ErrorCode.INVALID_INDENT_WIDTH, ex.getErrorCode());
    }

    @Test
    void testBacktickIdentifierCaseOption() {
        String sql = "SELECT `select`, `from` FROM `table`";

        SparkSqlFmtService.FormatOptions optsUpper = new SparkSqlFmtService.FormatOptions(
                SparkSqlFmtApiRequest.KeywordCase.UPPER, 4,
                SparkSqlFmtApiRequest.CommentPolicy.KEEP, true);
        SparkSqlFmtService.FormatResult resultUpper = service.format(sql, optsUpper);
        assertTrue(resultUpper.formattedSql().contains("`SELECT`"));
        assertTrue(resultUpper.formattedSql().contains("`FROM`"));
        assertTrue(resultUpper.formattedSql().contains("`TABLE`"));

        SparkSqlFmtService.FormatOptions optsPreserve = new SparkSqlFmtService.FormatOptions(
                SparkSqlFmtApiRequest.KeywordCase.UPPER, 4,
                SparkSqlFmtApiRequest.CommentPolicy.KEEP, false);
        SparkSqlFmtService.FormatResult resultPreserve = service.format(sql, optsPreserve);
        assertTrue(resultPreserve.formattedSql().contains("`select`"));
        assertTrue(resultPreserve.formattedSql().contains("`from`"));
    }

    @Test
    void testNestingDepthReporting() {
        String sql = "SELECT * FROM (SELECT * FROM (SELECT * FROM users))";
        SparkSqlFmtService.FormatResult result = service.format(sql, DEFAULT_OPTS);
        assertTrue(result.nestingDepth() >= 2);
    }
}
