package com.devtools.mongopipe.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.mongopipe.MongoPipeApiRequest;
import com.devtools.mongopipe.MongoPipeException;
import com.devtools.mongopipe.MongoPipeService;

/**
 * MongoDB 聚合管道服务核心单测。
 * 覆盖：多 stage 摘要、lookup witness、unknown stage、引用失败、深度截断、批量部分失败。
 * 禁止使用 @DisplayName。
 * 与任务 183 NoSQL 排版差异在注释中重申，不得跨包调用。
 */
class MongoPipeServiceTest {

    private final MongoPipeService service = new MongoPipeService();

    /** 中文说明：典型三 stage pipeline（$match+$group+$sort）摘要生成验证。 */
    @Test
    void testThreeStagePipelineSummaries() {
        String pipeline = "["
                + "{\"$match\":{\"status\":\"A\",\"amount\":{\"$gt\":500}}},"
                + "{\"$group\":{\"_id\":\"$cust_id\",\"total\":{\"$sum\":\"$amount\"}}},"
                + "{\"$sort\":{\"total\":-1}}"
                + "]";
        MongoPipeService.AnalysisResult r = service.analyze("pipe1", pipeline, false);
        assertTrue(r.success());
        assertEquals(3, r.stageCount());
        assertEquals(3, r.stageSummaries().size());
        assertEquals("$match", r.stageSummaries().get(0).stageName());
        assertEquals("$group", r.stageSummaries().get(1).stageName());
        assertEquals("$sort", r.stageSummaries().get(2).stageName());
        assertEquals("过滤类", r.stageSummaries().get(0).category());
        assertEquals("分组类", r.stageSummaries().get(1).category());
        assertEquals("排序类", r.stageSummaries().get(2).category());
    }

    /** 中文说明：$lookup 缺 as 字段触发 MISSING_REQUIRED_FIELD ERROR，不静默通过。 */
    @Test
    void testLookupMissingAsNotSilent() {
        String pipeline = "["
                + "{\"$match\":{\"status\":\"A\"}},"
                + "{\"$lookup\":{\"from\":\"orders\",\"localField\":\"order_id\",\"foreignField\":\"_id\"}}"
                + "]";
        MongoPipeService.AnalysisResult r = service.analyze("pipe2", pipeline, false);
        assertFalse(r.success());
        assertTrue(r.diagnostics().stream().anyMatch(d ->
                "MISSING_REQUIRED_FIELD".equals(d.code()) && "ERROR".equals(d.severity())));
        assertThrows(MongoPipeException.class,
                () -> service.analyze("pipe2", pipeline, true));
    }

    /** 中文说明：未知 stage（$customStage）触发 UNKNOWN_STAGE WARNING。 */
    @Test
    void testUnknownStageWarning() {
        String pipeline = "["
                + "{\"$match\":{\"status\":\"A\"}},"
                + "{\"$customStage\":{\"param1\":\"value1\"}}"
                + "]";
        MongoPipeService.AnalysisResult r = service.analyze("pipe3", pipeline, false);
        assertTrue(r.success());
        assertTrue(r.diagnostics().stream().anyMatch(d ->
                "UNKNOWN_STAGE".equals(d.code()) && "WARNING".equals(d.severity())));
        assertEquals("未知", r.stageSummaries().get(1).category());
    }

    /** 中文说明：$facet 复杂 stage 摘要生成验证。 */
    @Test
    void testFacetStageSummary() {
        String pipeline = "["
                + "{\"$match\":{\"status\":\"A\"}},"
                + "{\"$facet\":{"
                + "\"categorizedByTags\":[{\"$unwind\":\"$tags\"},{\"$sortByCount\":\"$tags\"}],"
                + "\"categorizedByPrice\":[{\"$match\":{\"price\":{\"$exists\":true}}},"
                + "{\"$bucket\":{\"groupBy\":\"$price\",\"boundaries\":[0,150,200,300,400],\"default\":\"Other\"}}]"
                + "}}"
                + "]";
        MongoPipeService.AnalysisResult r = service.analyze("pipe4", pipeline, false);
        assertTrue(r.success());
        assertEquals(2, r.stageCount());
        assertEquals("$facet", r.stageSummaries().get(1).stageName());
        assertEquals("分面类", r.stageSummaries().get(1).category());
        assertTrue(r.stageSummaries().get(1).summary().contains("多面聚合"));
    }

    /** 中文说明：重复 $match 触发 MERGE_MATCH 顺序建议占位。 */
    @Test
    void testDuplicateMatchSuggestion() {
        String pipeline = "["
                + "{\"$match\":{\"status\":\"A\"}},"
                + "{\"$group\":{\"_id\":\"$cust_id\",\"total\":{\"$sum\":\"$amount\"}}},"
                + "{\"$match\":{\"total\":{\"$gt\":1000}}}"
                + "]";
        MongoPipeService.AnalysisResult r = service.analyze("pipe5", pipeline, false);
        assertTrue(r.success());
        assertTrue(r.orderSuggestions().stream().anyMatch(s -> "MERGE_MATCH".equals(s.kind())));
    }

    /** 中文说明：字段引用未闭合 witness 检测——后续 stage 引用前面定义的字段。 */
    @Test
    void testFieldReferenceWitness() {
        String pipeline = "["
                + "{\"$project\":{\"name\":1,\"amount\":1}},"
                + "{\"$group\":{\"_id\":\"$undefinedField\",\"total\":{\"$sum\":\"$amount\"}}}"
                + "]";
        MongoPipeService.AnalysisResult r = service.analyze("pipe6", pipeline, false);
        assertTrue(r.success());
        assertTrue(r.referenceWitnesses().stream().anyMatch(w ->
                w.fieldPath().contains("undefinedField") && "WARNING".equals(w.severity())));
    }

    /** 中文说明：非法 JSON 数组结构抛 INVALID_JSON。 */
    @Test
    void testInvalidJsonRejected() {
        assertThrows(MongoPipeException.class,
                () -> service.analyze("pipe7", "not-an-array", false));
    }

    /** 中文说明：stage 数超 MAX_STAGES_PER_PIPELINE 抛 SIZE_REJECTED。 */
    @Test
    void testTooManyStagesRejected() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < 65; i++) {
            if (i > 0) {
                sb.append(",");
            }
            sb.append("{\"$match\":{\"field").append(i).append("\":\"v").append(i).append("\"}}");
        }
        sb.append("]");
        assertThrows(MongoPipeException.class,
                () -> service.analyze("big", sb.toString(), false));
    }

    /** 中文说明：批量部分失败——一条成功一条失败，返回 partialFailures。 */
    @Test
    void testBatchPartialFailure() {
        List<MongoPipeApiRequest> items = List.of(
                new MongoPipeApiRequest("ok",
                        "[{\"$match\":{\"status\":\"A\"}}]",
                        false),
                new MongoPipeApiRequest("bad", "garbage", false));
        MongoPipeService.BatchResult br = service.analyzeBatch(items);
        assertNotNull(br.results().get(0));
        assertNull(br.results().get(1));
        assertEquals(1, br.partialFailures().size());
        assertEquals(1, br.partialFailures().get(0).index());
    }

    /** 中文说明：批量条数超限 SIZE_REJECTED。 */
    @Test
    void testBatchTooLarge() {
        List<MongoPipeApiRequest> items = new ArrayList<>();
        for (int i = 0; i < 33; i++) {
            items.add(new MongoPipeApiRequest("p" + i,
                    "[{\"$match\":{\"status\":\"A\"}}]",
                    false));
        }
        assertThrows(MongoPipeException.class, () -> service.analyzeBatch(items));
    }

    /** 中文说明：$unwind 数组展开 stage 摘要生成验证。 */
    @Test
    void testUnwindStageSummary() {
        String pipeline = "["
                + "{\"$unwind\":\"$items\"},"
                + "{\"$match\":{\"items.quantity\":{\"$gt\":5}}}"
                + "]";
        MongoPipeService.AnalysisResult r = service.analyze("pipe8", pipeline, false);
        assertTrue(r.success());
        assertEquals("$unwind", r.stageSummaries().get(0).stageName());
        assertEquals("展开类", r.stageSummaries().get(0).category());
        assertTrue(r.stageSummaries().get(0).summary().contains("$items"));
    }

    /** 中文说明：循环引用字段样例——引用系统变量 $$ROOT 不触发 witness。 */
    @Test
    void testSystemVariableIgnored() {
        String pipeline = "["
                + "{\"$replaceRoot\":{\"newRoot\":\"$$ROOT\"}}"
                + "]";
        MongoPipeService.AnalysisResult r = service.analyze("pipe9", pipeline, false);
        assertTrue(r.success());
        assertTrue(r.referenceWitnesses().isEmpty());
    }

    /** 中文说明：$unionWith 复杂 stage 摘要占位验证。 */
    @Test
    void testUnionWithSummary() {
        String pipeline = "["
                + "{\"$unionWith\":{\"coll\":\"orders\",\"pipeline\":[{\"$match\":{\"status\":\"A\"}}]}}"
                + "]";
        MongoPipeService.AnalysisResult r = service.analyze("pipe10", pipeline, false);
        assertTrue(r.success());
        assertEquals("$unionWith", r.stageSummaries().get(0).stageName());
        assertEquals("集合类", r.stageSummaries().get(0).category());
        assertTrue(r.stageSummaries().get(0).summary().contains("orders"));
    }
}
