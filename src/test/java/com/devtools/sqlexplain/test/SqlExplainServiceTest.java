package com.devtools.sqlexplain.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.sqlexplain.SqlExplainParser;
import com.devtools.sqlexplain.SqlExplainService;
import com.devtools.sqlexplain.SqlExplainLimits;

/**
 * SQL 执行计划分析服务单测。
 * 覆盖：cost/actual 抽取、Seq Scan 警告、Top-N 慢节点、Nested Loop 边界。
 * 不使用 @DisplayName。
 * 构造嵌套节点与损坏行样例满足抽取契约，不得以仅 Seq Scan 单行跳过 Nested Loop 边界。
 */
class SqlExplainServiceTest {

    private final SqlExplainService service = new SqlExplainService();

    @Test
    void testPostgresAnalyzeCostAndActualExtraction() {
        String planText = """
                Nested Loop  (cost=0.00..500.00 rows=1000 width=64) (actual time=0.010..10.500 rows=950 loops=1)
                  ->  Index Scan using idx_users_id on users  (cost=0.00..50.00 rows=100 width=32) (actual time=0.005..0.500 rows=100 loops=1)
                  ->  Seq Scan on orders  (cost=0.00..4.50 rows=10 width=32) (actual time=0.010..0.100 rows=10 loops=100)
                """;

        SqlExplainService.AnalysisResult r = service.analyze(
                "p1", planText, "POSTGRES", 5, 10.0, false);

        assertEquals("p1", r.planId());
        assertEquals("POSTGRES", r.detectedDialect());
        assertEquals(3, r.totalNodes());
        assertTrue(r.isAnalyzed());
        assertFalse(r.isTruncated());

        assertNotNull(r.maxCostWitness());
        assertEquals("Nested Loop", r.maxCostWitness().nodeType());
        assertEquals(500.0, r.maxCostWitness().costTotal(), 0.001);

        assertNotNull(r.maxTimeWitness());
        assertEquals("Nested Loop", r.maxTimeWitness().nodeType());
        assertEquals(10.5, r.maxTimeWitness().actualTimeTotal(), 0.001);

        assertNotNull(r.nodeTypeDistribution());
        assertEquals(3, r.nodeTypeDistribution().size());
    }

    @Test
    void testSeqScanWarningWithNestedLoop() {
        String planText = """
                Nested Loop  (cost=0.00..1000.00 rows=10000 width=128)
                  ->  Hash Join  (cost=100.00..500.00 rows=1000 width=64)
                        ->  Seq Scan on users  (cost=0.00..100.00 rows=10000 width=32)
                        ->  Hash  (cost=50.00..50.00 rows=1000 width=32)
                              ->  Index Scan using idx_orders_status on orders  (cost=0.00..50.00 rows=1000 width=32)
                  ->  Seq Scan on order_items  (cost=0.00..0.50 rows=10 width=64)
                """;

        SqlExplainService.AnalysisResult r = service.analyze(
                "p2", planText, "POSTGRES", 3, 10.0, false);

        assertNotNull(r.seqScanWarnings());
        assertEquals(2, r.seqScanWarnings().size());

        List<String> tables = r.seqScanWarnings().stream()
                .map(w -> w.tableName())
                .toList();
        assertTrue(tables.contains("users"));
        assertTrue(tables.contains("order_items"));

        assertNotNull(r.highlights());
        assertTrue(r.highlights().stream()
                .anyMatch(h -> h.contains("Seq Scan")));
    }

    @Test
    void testTopNSlowNodesDeterministicOrder() {
        String planText = """
                Aggregate  (cost=1000.00..1000.50 rows=1 width=8) (actual time=100.000..100.500 rows=1 loops=1)
                  ->  Sort  (cost=800.00..900.00 rows=10000 width=64) (actual time=80.000..90.000 rows=10000 loops=1)
                        ->  Seq Scan on big_table  (cost=0.00..200.00 rows=10000 width=64) (actual time=0.010..20.000 rows=10000 loops=1)
                          ->  Nested Loop  (cost=0.00..50.00 rows=1 width=32) (actual time=0.001..0.010 rows=1 loops=10000)
                """;

        SqlExplainService.AnalysisResult r = service.analyze(
                "p3", planText, "POSTGRES", 3, 10.0, false);

        assertNotNull(r.topSlowNodes());
        assertEquals(3, r.topSlowNodes().size());

        assertEquals(1, r.topSlowNodes().get(0).rank());
        assertEquals("Aggregate", r.topSlowNodes().get(0).nodeType());
        assertEquals(100.5, r.topSlowNodes().get(0).actualTimeTotal(), 0.001);

        assertEquals(2, r.topSlowNodes().get(1).rank());
        assertEquals("Sort", r.topSlowNodes().get(1).nodeType());

        assertEquals(3, r.topSlowNodes().get(2).rank());
        assertEquals("Seq Scan", r.topSlowNodes().get(2).nodeType());
    }

    @Test
    void testDeviationWarnings() {
        String planText = """
                Nested Loop  (cost=0.00..100.00 rows=10 width=64) (actual time=0.010..10.000 rows=1000 loops=1)
                  ->  Seq Scan on users  (cost=0.00..50.00 rows=100 width=32) (actual time=0.005..5.000 rows=100 loops=1)
                  ->  Index Scan using idx_orders on orders  (cost=0.00..5.00 rows=1 width=32) (actual time=0.001..0.050 rows=10 loops=100)
                """;

        SqlExplainService.AnalysisResult r = service.analyze(
                "p4", planText, "POSTGRES", 10, 5.0, false);

        assertNotNull(r.deviationWarnings());
        assertEquals(2, r.deviationWarnings().size());

        boolean hasNestedLoopDeviation = r.deviationWarnings().stream()
                .anyMatch(w -> "Nested Loop".equals(w.nodeType()));
        assertTrue(hasNestedLoopDeviation);
    }

    @Test
    void testMysqlPlanParsing() {
        String planText = """
                |   |->   TABLE SCAN `users`  (cost=100.00 rows=1000)
                |   |->   INDEX SCAN `orders` USING `idx_user_id`  (cost=50.00 rows=100)
                """;

        SqlExplainService.AnalysisResult r = service.analyze(
                "p5", planText, "MYSQL", 5, 10.0, false);

        assertEquals("MYSQL", r.detectedDialect());
        assertEquals(2, r.totalNodes());
        assertFalse(r.isAnalyzed());

        assertEquals(1, r.seqScanWarnings().size());
        assertEquals("users", r.seqScanWarnings().get(0).tableName());
    }
}
