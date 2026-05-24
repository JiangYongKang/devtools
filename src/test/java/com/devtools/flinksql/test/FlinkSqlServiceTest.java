package com.devtools.flinksql.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.devtools.flinksql.FlinkSqlService;

/**
 * Flink SQL 窗口语义注释服务单测。
 * 覆盖：TUMBLE/HOP/SESSION 注释骨架、time attribute 缺失警告、未知窗口标记。
 * 不使用 @DisplayName；与任务 018/189 的测试不重合。
 */
class FlinkSqlServiceTest {

    private final FlinkSqlService service = new FlinkSqlService();

    /** 中文说明：TUMBLE 窗口注释骨架——含 WATERMARK 声明的 event time 场景。 */
    @Test
    void testTumbleWindowAnnotationWithWatermark() {
        String sql = "CREATE TABLE orders (\n"
                + "  order_id STRING,\n"
                + "  amount DECIMAL,\n"
                + "  order_time TIMESTAMP(3),\n"
                + "  WATERMARK FOR order_time AS order_time - INTERVAL '5' SECOND\n"
                + ") WITH (\n"
                + "  'connector' = 'kafka'\n"
                + ");\n"
                + "SELECT TUMBLE_START(order_time, INTERVAL '1' HOUR), COUNT(*)\n"
                + "FROM orders GROUP BY TUMBLE(order_time, INTERVAL '1' HOUR)";
        FlinkSqlService.AnalysisResult r = service.analyze("sql-tumble", sql);
        assertEquals("sql-tumble", r.sqlId());
        assertTrue(r.windowCount() >= 1);
        assertTrue(r.success());
        assertFalse(r.windowAnnotations().isEmpty());
        assertEquals("GROUP_WINDOW", r.windowAnnotations().get(0).windowKind());
        assertEquals("TUMBLE", r.windowAnnotations().get(0).windowFunction());
        assertNotNull(r.windowAnnotations().get(0).timeAttributeName());
        assertTrue(r.timeAttributePlaceholders().stream()
                .anyMatch(p -> "EVENT_TIME".equals(p.attributeType())));
        assertFalse(r.watermarkPlaceholders().isEmpty());
    }

    /** 中文说明：HOP 窗口注释骨架——含 PROCTIME 声明的场景。 */
    @Test
    void testHopWindowAnnotationWithProcTime() {
        String sql = "CREATE TABLE clicks (\n"
                + "  user_id STRING,\n"
                + "  page STRING,\n"
                + "  proc_time AS PROCTIME()\n"
                + ") WITH (\n"
                + "  'connector' = 'datagen'\n"
                + ");\n"
                + "SELECT HOP_START(proc_time, INTERVAL '10' SECOND, INTERVAL '1' MINUTE), COUNT(*)\n"
                + "FROM clicks GROUP BY HOP(proc_time, INTERVAL '10' SECOND, INTERVAL '1' MINUTE)";
        FlinkSqlService.AnalysisResult r = service.analyze("sql-hop", sql);
        assertEquals("sql-hop", r.sqlId());
        assertTrue(r.windowCount() >= 1);
        assertTrue(r.success());
        assertTrue(r.windowAnnotations().stream()
                .anyMatch(a -> "HOP".equals(a.windowFunction())));
        assertTrue(r.timeAttributePlaceholders().stream()
                .anyMatch(p -> "PROC_TIME".equals(p.attributeType())));
    }

    /** 中文说明：SESSION 窗口注释骨架——session gap 参数提取场景。 */
    @Test
    void testSessionWindowAnnotation() {
        String sql = "SELECT SESSION_START(ts, INTERVAL '30' SECOND), user_id, COUNT(*)\n"
                + "FROM events GROUP BY SESSION(ts, INTERVAL '30' SECOND), user_id";
        FlinkSqlService.AnalysisResult r = service.analyze("sql-session", sql);
        assertEquals("sql-session", r.sqlId());
        assertTrue(r.windowCount() >= 1);
        assertTrue(r.windowAnnotations().stream()
                .anyMatch(a -> "SESSION".equals(a.windowFunction())));
    }

    /** 中文说明：缺失 time attribute 警告——未声明时间属性的窗口触发 MISSING_TIME_ATTRIBUTE。 */
    @Test
    void testMissingTimeAttributeWarning() {
        String sql = "SELECT TUMBLE_START(col1, INTERVAL '1' HOUR), COUNT(*)\n"
                + "FROM no_watermark_table GROUP BY TUMBLE(col1, INTERVAL '1' HOUR)";
        FlinkSqlService.AnalysisResult r = service.analyze("sql-no-time", sql);
        assertTrue(r.diagnostics().stream()
                .anyMatch(d -> "MISSING_TIME_ATTRIBUTE".equals(d.code())));
        assertTrue(r.diagnostics().stream()
                .anyMatch(d -> "WARNING".equals(d.severity())));
    }

    /** 中文说明：未知窗口函数标记——触发 UNKNOWN_WINDOW_FUNCTION。 */
    @Test
    void testUnknownWindowFunctionMarking() {
        String sql = "SELECT UNKNOWN_WINDOW(col, INTERVAL '1' HOUR), COUNT(*)\n"
                + "FROM t GROUP BY UNKNOWN_WINDOW(col, INTERVAL '1' HOUR)";
        FlinkSqlService.AnalysisResult r = service.analyze("sql-unknown", sql);
        assertTrue(r.diagnostics().stream()
                .anyMatch(d -> "UNKNOWN_WINDOW_FUNCTION".equals(d.code())));
    }

    /** 中文说明：OVER 窗口占位标记——识别 OVER 关键字位置。 */
    @Test
    void testOverWindowPlaceholder() {
        String sql = "SELECT user_id, amount,\n"
                + "  COUNT(*) OVER (PARTITION BY user_id ORDER BY proc_time RANGE BETWEEN INTERVAL '1' HOUR PRECEDING AND CURRENT ROW)\n"
                + "FROM orders";
        FlinkSqlService.AnalysisResult r = service.analyze("sql-over", sql);
        assertTrue(r.windowAnnotations().stream()
                .anyMatch(a -> "OVER_WINDOW".equals(a.windowKind())));
    }
}
