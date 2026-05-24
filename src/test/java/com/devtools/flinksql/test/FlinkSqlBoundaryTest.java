package com.devtools.flinksql.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.devtools.flinksql.FlinkSqlException;
import com.devtools.flinksql.FlinkSqlLimits;
import com.devtools.flinksql.FlinkSqlService;

/**
 * Flink SQL 窗口语义注释边界单测。
 * 覆盖：体量拒绝、CUMULATE 占位、批量上界、空输入。
 * 不使用 @DisplayName；与任务 018/189 的边界测试不重合。
 */
class FlinkSqlBoundaryTest {

    private final FlinkSqlService service = new FlinkSqlService();

    /** 中文说明：体量拒绝——超过 MAX_SQL_BYTES 触发 SIZE_REJECTED。 */
    @Test
    void testSizeRejectedBeyondMaxBytes() {
        StringBuilder sb = new StringBuilder("SELECT ");
        while (sb.toString().getBytes().length <= FlinkSqlLimits.MAX_SQL_BYTES) {
            sb.append("TUMBLE(col, INTERVAL '1' HOUR), ");
        }
        FlinkSqlException ex = assertThrows(FlinkSqlException.class,
                () -> service.analyze("big-sql", sb.toString()));
        assertEquals(FlinkSqlException.ErrorCode.SIZE_REJECTED, ex.getErrorCode());
    }

    /** 中文说明：CUMULATE 窗口占位——识别 CUMULATE 函数。 */
    @Test
    void testCumulateWindowPlaceholder() {
        String sql = "SELECT CUMULATE_START(ts, INTERVAL '1' HOUR, INTERVAL '1' DAY), COUNT(*) "
                + "FROM t GROUP BY CUMULATE(ts, INTERVAL '1' HOUR, INTERVAL '1' DAY)";
        FlinkSqlService.AnalysisResult r = service.analyze("cumulate-01", sql);
        assertTrue(r.windowAnnotations().stream()
                .anyMatch(a -> "CUMULATE".equals(a.windowFunction())));
    }

    /** 中文说明：批量条数上界——超过 MAX_BATCH_ITEMS 触发 SIZE_REJECTED。 */
    @Test
    void testBatchSizeRejectedBeyondMaxItems() {
        java.util.List<com.devtools.flinksql.FlinkSqlApiRequest> items = new java.util.ArrayList<>();
        String sampleSql = "SELECT TUMBLE(ts, INTERVAL '1' HOUR) FROM t";
        for (int i = 0; i <= FlinkSqlLimits.MAX_BATCH_ITEMS; i++) {
            items.add(new com.devtools.flinksql.FlinkSqlApiRequest("sql-" + i, sampleSql));
        }
        FlinkSqlException ex = assertThrows(FlinkSqlException.class,
                () -> service.analyzeBatch(items));
        assertEquals(FlinkSqlException.ErrorCode.SIZE_REJECTED, ex.getErrorCode());
    }

    /** 中文说明：空输入——空字符串触发 INVALID_FORMAT。 */
    @Test
    void testEmptyInputInvalidFormat() {
        FlinkSqlException ex = assertThrows(FlinkSqlException.class,
                () -> service.analyze("empty", ""));
        assertEquals(FlinkSqlException.ErrorCode.INVALID_FORMAT, ex.getErrorCode());
    }

    /** 中文说明：null 输入——null SQL 触发 INVALID_FORMAT。 */
    @Test
    void testNullInputInvalidFormat() {
        FlinkSqlException ex = assertThrows(FlinkSqlException.class,
                () -> service.analyze("null-sql", null));
        assertEquals(FlinkSqlException.ErrorCode.INVALID_FORMAT, ex.getErrorCode());
    }

    /** 中文说明：无窗口 SQL——返回空窗口列表但 success=true。 */
    @Test
    void testNoWindowSqlReturnsEmpty() {
        String sql = "SELECT * FROM orders WHERE amount > 100";
        FlinkSqlService.AnalysisResult r = service.analyze("no-window", sql);
        assertEquals(0, r.windowCount());
        assertTrue(r.success());
        assertTrue(r.windowAnnotations().isEmpty());
    }

    /** 中文说明：批量 null 输入——null batch 触发 INVALID_FORMAT。 */
    @Test
    void testBatchNullInputInvalidFormat() {
        FlinkSqlException ex = assertThrows(FlinkSqlException.class,
                () -> service.analyzeBatch(null));
        assertEquals(FlinkSqlException.ErrorCode.INVALID_FORMAT, ex.getErrorCode());
    }
}
