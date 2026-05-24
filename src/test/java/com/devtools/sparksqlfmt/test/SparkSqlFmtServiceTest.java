package com.devtools.sparksqlfmt.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.sparksqlfmt.SparkSqlFmtApiRequest;
import com.devtools.sparksqlfmt.SparkSqlFmtApiResponse;
import com.devtools.sparksqlfmt.SparkSqlFmtException;
import com.devtools.sparksqlfmt.SparkSqlFmtService;

class SparkSqlFmtServiceTest {

    private final SparkSqlFmtService service = new SparkSqlFmtService();

    @Test
    void testCteFormattingAndChainSummary() {
        String sql = "WITH sales AS (SELECT id, amount FROM orders WHERE status = 'complete'), "
                + "summary AS (SELECT sum(amount) AS total FROM sales) "
                + "SELECT * FROM summary";

        SparkSqlFmtService.FormatOptions opts = new SparkSqlFmtService.FormatOptions(
                SparkSqlFmtApiRequest.KeywordCase.UPPER,
                4,
                SparkSqlFmtApiRequest.CommentPolicy.KEEP,
                false);

        SparkSqlFmtService.FormatResult result = service.format(sql, opts);

        assertTrue(result.success());
        assertNotNull(result.formattedSql());
        assertTrue(result.formattedSql().contains("WITH"));
        assertTrue(result.formattedSql().contains("sales"));
        assertTrue(result.formattedSql().contains("summary"));

        List<SparkSqlFmtApiResponse.CteSummary> cteChain = result.cteChain();
        assertNotNull(cteChain);
        assertEquals(2, cteChain.size());
        assertEquals("sales", cteChain.get(0).name());
        assertEquals("summary", cteChain.get(1).name());
    }

    @Test
    void testKeywordCaseOptions() {
        String sql = "select id, name from users where status = 'active'";

        SparkSqlFmtService.FormatOptions upperOpts = new SparkSqlFmtService.FormatOptions(
                SparkSqlFmtApiRequest.KeywordCase.UPPER,
                4,
                SparkSqlFmtApiRequest.CommentPolicy.KEEP,
                false);
        SparkSqlFmtService.FormatResult upperResult = service.format(sql, upperOpts);
        assertTrue(upperResult.formattedSql().contains("SELECT"));
        assertTrue(upperResult.formattedSql().contains("FROM"));
        assertTrue(upperResult.formattedSql().contains("WHERE"));

        SparkSqlFmtService.FormatOptions lowerOpts = new SparkSqlFmtService.FormatOptions(
                SparkSqlFmtApiRequest.KeywordCase.LOWER,
                4,
                SparkSqlFmtApiRequest.CommentPolicy.KEEP,
                false);
        SparkSqlFmtService.FormatResult lowerResult = service.format(sql, lowerOpts);
        assertTrue(lowerResult.formattedSql().contains("select"));
        assertTrue(lowerResult.formattedSql().contains("from"));
        assertTrue(lowerResult.formattedSql().contains("where"));

        SparkSqlFmtService.FormatOptions preserveOpts = new SparkSqlFmtService.FormatOptions(
                SparkSqlFmtApiRequest.KeywordCase.PRESERVE,
                4,
                SparkSqlFmtApiRequest.CommentPolicy.KEEP,
                false);
        SparkSqlFmtService.FormatResult preserveResult = service.format(sql, preserveOpts);
        assertTrue(preserveResult.formattedSql().contains("select"));
    }

    @Test
    void testSparkExtensionClauseWarning() {
        String sql = "SELECT t.id, t.value FROM table1 LATERAL VIEW explode(array_col) t AS id, value";

        SparkSqlFmtService.FormatOptions opts = new SparkSqlFmtService.FormatOptions(
                SparkSqlFmtApiRequest.KeywordCase.UPPER,
                4,
                SparkSqlFmtApiRequest.CommentPolicy.KEEP,
                false);

        SparkSqlFmtService.FormatResult result = service.format(sql, opts);

        assertNotNull(result.unsupportedClauses());
        assertFalse(result.unsupportedClauses().isEmpty());
        assertEquals("LATERAL_VIEW", result.unsupportedClauses().get(0).clauseType());
    }

    @Test
    void testBatchPartialFailures() {
        SparkSqlFmtService.BatchItem item1 = new SparkSqlFmtService.BatchItem(
                "SELECT 1",
                new SparkSqlFmtService.FormatOptions(
                        SparkSqlFmtApiRequest.KeywordCase.UPPER, 4,
                        SparkSqlFmtApiRequest.CommentPolicy.KEEP, false));

        SparkSqlFmtService.BatchItem item2 = new SparkSqlFmtService.BatchItem(
                null,
                new SparkSqlFmtService.FormatOptions(
                        SparkSqlFmtApiRequest.KeywordCase.UPPER, 4,
                        SparkSqlFmtApiRequest.CommentPolicy.KEEP, false));

        SparkSqlFmtService.BatchItem item3 = new SparkSqlFmtService.BatchItem(
                "SELECT name FROM users",
                new SparkSqlFmtService.FormatOptions(
                        SparkSqlFmtApiRequest.KeywordCase.UPPER, 4,
                        SparkSqlFmtApiRequest.CommentPolicy.KEEP, false));

        List<SparkSqlFmtService.BatchItem> items = List.of(item1, item2, item3);
        SparkSqlFmtService.BatchResult result = service.formatBatch(items);

        assertNotNull(result.results());
        assertEquals(3, result.results().size());
        assertNotNull(result.results().get(0));
        assertNull(result.results().get(1));
        assertNotNull(result.results().get(2));

        assertNotNull(result.partialFailures());
        assertEquals(1, result.partialFailures().size());
        assertEquals(1, result.partialFailures().get(0).index());
        assertEquals("NULL_INPUT", result.partialFailures().get(0).errorCode());
    }

    @Test
    void testCommentPolicy() {
        String sql = "SELECT -- this is a line comment\n    id\nFROM users /* block comment */\nWHERE status = 'active'";

        SparkSqlFmtService.FormatOptions keepOpts = new SparkSqlFmtService.FormatOptions(
                SparkSqlFmtApiRequest.KeywordCase.UPPER, 4,
                SparkSqlFmtApiRequest.CommentPolicy.KEEP, false);
        SparkSqlFmtService.FormatResult keepResult = service.format(sql, keepOpts);
        assertTrue(keepResult.formattedSql().contains("--") || keepResult.formattedSql().contains("/*"));

        SparkSqlFmtService.FormatOptions removeOpts = new SparkSqlFmtService.FormatOptions(
                SparkSqlFmtApiRequest.KeywordCase.UPPER, 4,
                SparkSqlFmtApiRequest.CommentPolicy.REMOVE, false);
        SparkSqlFmtService.FormatResult removeResult = service.format(sql, removeOpts);
        assertFalse(removeResult.formattedSql().contains("--"));
        assertFalse(removeResult.formattedSql().contains("/*"));
    }
}
