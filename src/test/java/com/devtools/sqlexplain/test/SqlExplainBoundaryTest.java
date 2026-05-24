package com.devtools.sqlexplain.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.sqlexplain.SqlExplainException;
import com.devtools.sqlexplain.SqlExplainService;
import com.devtools.sqlexplain.SqlExplainApiRequest;

/**
 * SQL 执行计划边界条件单测。
 * 覆盖：格式未知、节点截断、空输入、批量部分失败。
 * 不使用 @DisplayName。
 */
class SqlExplainBoundaryTest {

    private final SqlExplainService service = new SqlExplainService();

    @Test
    void testUnknownFormat() {
        String planText = "this is not a valid explain plan output";

        SqlExplainException ex = assertThrows(SqlExplainException.class, () -> {
            service.analyze("p1", planText, "AUTO", 5, 10.0, false);
        });

        assertEquals(SqlExplainException.ErrorCode.FORMAT_UNKNOWN, ex.getErrorCode());
    }

    @Test
    void testNullInput() {
        SqlExplainException ex = assertThrows(SqlExplainException.class, () -> {
            service.analyze("p1", null, "AUTO", 5, 10.0, false);
        });

        assertEquals(SqlExplainException.ErrorCode.NULL_INPUT, ex.getErrorCode());
    }

    @Test
    void testEmptyInput() {
        SqlExplainException ex = assertThrows(SqlExplainException.class, () -> {
            service.analyze("p1", "", "AUTO", 5, 10.0, false);
        });

        assertEquals(SqlExplainException.ErrorCode.EMPTY_INPUT, ex.getErrorCode());
    }

    @Test
    void testBlankInput() {
        SqlExplainException ex = assertThrows(SqlExplainException.class, () -> {
            service.analyze("p1", "   \n\t  ", "AUTO", 5, 10.0, false);
        });

        assertEquals(SqlExplainException.ErrorCode.EMPTY_INPUT, ex.getErrorCode());
    }

    @Test
    void testBatchPartialFailure() {
        List<SqlExplainApiRequest> items = new ArrayList<>();
        items.add(new SqlExplainApiRequest(
                "ok1",
                """
                Nested Loop  (cost=0.00..100.00 rows=10 width=64)
                  ->  Seq Scan on users  (cost=0.00..50.00 rows=100 width=32)
                """,
                "POSTGRES", null, 5, 10.0, false));
        items.add(new SqlExplainApiRequest(
                "bad1",
                "garbage text",
                "AUTO", null, 5, 10.0, false));
        items.add(new SqlExplainApiRequest(
                "ok2",
                """
                Index Scan using idx_pk on orders  (cost=0.00..10.00 rows=1 width=32)
                """,
                "POSTGRES", null, 5, 10.0, false));
        items.add(null);

        SqlExplainService.BatchResult br = service.analyzeBatch(items);

        assertNotNull(br.results());
        assertEquals(4, br.results().size());

        assertNotNull(br.results().get(0));
        assertEquals("ok1", br.results().get(0).planId());

        assertNull(br.results().get(1));

        assertNotNull(br.results().get(2));
        assertEquals("ok2", br.results().get(2).planId());

        assertNull(br.results().get(3));

        assertNotNull(br.partialFailures());
        assertEquals(2, br.partialFailures().size());

        assertEquals(1, br.partialFailures().get(0).index());
        assertEquals("FORMAT_UNKNOWN", br.partialFailures().get(0).errorCode());

        assertEquals(3, br.partialFailures().get(1).index());
        assertEquals("INVALID_FORMAT", br.partialFailures().get(1).errorCode());
    }

    @Test
    void testBatchTooLarge() {
        List<SqlExplainApiRequest> items = new ArrayList<>(
                java.util.Collections.nCopies(100,
                        new SqlExplainApiRequest("p", "dummy", "POSTGRES", null, 5, 10.0, false)));

        SqlExplainException ex = assertThrows(SqlExplainException.class, () -> {
            service.analyzeBatch(items);
        });

        assertEquals(SqlExplainException.ErrorCode.BATCH_TOO_LARGE, ex.getErrorCode());
    }

    @Test
    void testEmptyBatch() {
        SqlExplainService.BatchResult br = service.analyzeBatch(List.of());

        assertNotNull(br.results());
        assertEquals(0, br.results().size());
        assertNotNull(br.partialFailures());
        assertEquals(0, br.partialFailures().size());
    }

    @Test
    void testNullBatch() {
        SqlExplainException ex = assertThrows(SqlExplainException.class, () -> {
            service.analyzeBatch(null);
        });

        assertEquals(SqlExplainException.ErrorCode.INVALID_FORMAT, ex.getErrorCode());
    }

    @Test
    void testIncludeNodeDetails() {
        String planText = """
                Nested Loop  (cost=0.00..100.00 rows=10 width=64)
                  ->  Seq Scan on users  (cost=0.00..50.00 rows=100 width=32)
                  ->  Index Scan using idx_orders on orders  (cost=0.00..5.00 rows=1 width=32)
                """;

        SqlExplainService.AnalysisResult r = service.analyze(
                "p1", planText, "POSTGRES", 5, 10.0, true);

        assertNotNull(r.nodeDetails());
        assertEquals(3, r.nodeDetails().size());
        assertTrue(r.nodeDetails().get(1).isSeqScan());
        assertTrue(r.nodeDetails().get(2).isIndexScan());
    }

    @Test
    void testExcludeNodeDetailsByDefault() {
        String planText = """
                Nested Loop  (cost=0.00..100.00 rows=10 width=64)
                  ->  Seq Scan on users  (cost=0.00..50.00 rows=100 width=32)
                """;

        SqlExplainService.AnalysisResult r = service.analyze(
                "p1", planText, "POSTGRES", 5, 10.0, false);

        assertNull(r.nodeDetails());
    }
}
