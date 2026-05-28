package com.devtools.topicpage.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.topicpage.ComponentTypeTable;
import com.devtools.topicpage.TopicPageApiRequest;
import com.devtools.topicpage.TopicPageException;
import com.devtools.topicpage.TopicPageService;

/**
 * 专题页面编排服务核心单测。
 * 覆盖：合法编排、环 witness、缺失必选、组件未知、草稿截断、批量部分失败。
 * 禁止使用 @DisplayName。
 * 与其他任务差异在注释中重申，不得跨包调用。
 */
class TopicPageServiceTest {

    private final TopicPageService service = new TopicPageService();

    /** 中文说明：构造典型合法编排（含 PAGE_HEADER），验证编排合法、草稿保存成功。 */
    @Test
    void testValidOrchestrationSavesDraft() {
        String layout = buildValidLayout();
        TopicPageService.AnalysisResult r = service.analyzeAndSaveDraft(
                "topic-001", layout, false, "idem-001", "orchestration-rule-v1.0.0");
        assertTrue(r.success());
        assertTrue(r.valid());
        assertTrue(r.draftSaved());
        assertNotNull(r.draftVersion());
        assertTrue(r.draftVersion().startsWith("draft-v1-topic-001-"));
        assertEquals(3, r.componentCount());
        assertEquals(0, r.dependencyEdgeCount());
        assertEquals(0, r.cycleWitnesses().size());
        assertEquals(0, r.missingRequired().size());
        assertEquals(0, r.unknownComponents().size());
    }

    /** 中文说明：环依赖检测——A->B, B->A 触发 DEPENDENCY_CYCLE ERROR witness。 */
    @Test
    void testCycleDependencyDetected() {
        String layout = "{"
                + "\"ruleVersion\":\"orchestration-rule-v1.0.0\","
                + "\"components\":["
                + "{\"id\":\"comp-a\",\"type\":\"TEXT_BLOCK\",\"parentId\":null},"
                + "{\"id\":\"comp-b\",\"type\":\"TEXT_BLOCK\",\"parentId\":null},"
                + "{\"id\":\"header\",\"type\":\"PAGE_HEADER\",\"parentId\":null}"
                + "],"
                + "\"dependencies\":["
                + "{\"from\":\"comp-a\",\"to\":\"comp-b\"},"
                + "{\"from\":\"comp-b\",\"to\":\"comp-a\"}"
                + "]}";
        TopicPageService.AnalysisResult r = service.analyzeAndSaveDraft(
                "topic-cycle", layout, false, "idem-cycle", "orchestration-rule-v1.0.0");
        assertFalse(r.success());
        assertFalse(r.valid());
        assertFalse(r.draftSaved());
        assertNotNull(r.cannotSaveReason());
        assertTrue(r.cannotSaveReason().contains("cycles=1"));
        assertEquals(1, r.cycleWitnesses().size());
        assertEquals("DEPENDENCY_CYCLE", r.cycleWitnesses().getFirst().kind());
        assertEquals("ERROR", r.cycleWitnesses().getFirst().severity());
        assertTrue(r.cycleWitnesses().getFirst().path().size() >= 3);
        assertEquals(r.cycleWitnesses().getFirst().path().getFirst(),
                r.cycleWitnesses().getFirst().path().getLast());
    }

    /** 中文说明：环依赖 + failOnCycle=true 触发 CYCLE_BLOCKED 异常。 */
    @Test
    void testCycleBlockedWhenFailOnCycle() {
        String layout = "{"
                + "\"ruleVersion\":\"orchestration-rule-v1.0.0\","
                + "\"components\":["
                + "{\"id\":\"x\",\"type\":\"PAGE_HEADER\",\"parentId\":null},"
                + "{\"id\":\"y\",\"type\":\"TEXT_BLOCK\",\"parentId\":null}"
                + "],"
                + "\"dependencies\":["
                + "{\"from\":\"x\",\"to\":\"y\"},"
                + "{\"from\":\"y\",\"to\":\"x\"}"
                + "]}";
        assertThrows(TopicPageException.class, () ->
                service.analyzeAndSaveDraft(
                        "topic-block", layout, true, "idem-block", "orchestration-rule-v1.0.0"));
    }

    /** 中文说明：缺失必选组件 PAGE_HEADER，触发 MISSING_REQUIRED。 */
    @Test
    void testMissingRequiredComponent() {
        String layout = "{"
                + "\"ruleVersion\":\"orchestration-rule-v1.0.0\","
                + "\"components\":["
                + "{\"id\":\"text1\",\"type\":\"TEXT_BLOCK\",\"parentId\":null}"
                + "]}";
        TopicPageService.AnalysisResult r = service.analyzeAndSaveDraft(
                "topic-missing", layout, false, "idem-missing", "orchestration-rule-v1.0.0");
        assertFalse(r.success());
        assertFalse(r.valid());
        assertEquals(1, r.missingRequired().size());
        assertEquals("PAGE_HEADER", r.missingRequired().getFirst().requiredType());
        assertEquals("ERROR", r.missingRequired().getFirst().severity());
        assertTrue(r.cannotSaveReason().contains("missingRequired=1"));
    }

    /** 中文说明：未知组件类型触发 UNKNOWN_COMPONENT_TYPE。 */
    @Test
    void testUnknownComponentType() {
        String layout = "{"
                + "\"ruleVersion\":\"orchestration-rule-v1.0.0\","
                + "\"components\":["
                + "{\"id\":\"h\",\"type\":\"PAGE_HEADER\",\"parentId\":null},"
                + "{\"id\":\"unknown\",\"type\":\"MAGIC_WIDGET\",\"parentId\":null}"
                + "]}";
        TopicPageService.AnalysisResult r = service.analyzeAndSaveDraft(
                "topic-unknown", layout, false, "idem-unknown", "orchestration-rule-v1.0.0");
        assertFalse(r.success());
        assertEquals(1, r.unknownComponents().size());
        assertEquals("MAGIC_WIDGET", r.unknownComponents().getFirst().unknownType());
        assertEquals("ERROR", r.unknownComponents().getFirst().severity());
        assertTrue(r.cannotSaveReason().contains("unknownComponents=1"));
    }

    /** 中文说明：布局冲突——GRID_LAYOUT 子组件数超过 12 触发 TOO_MANY_CHILDREN。 */
    @Test
    void testLayoutConflictTooManyChildren() {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"ruleVersion\":\"orchestration-rule-v1.0.0\",\"components\":[");
        sb.append("{\"id\":\"h\",\"type\":\"PAGE_HEADER\",\"parentId\":null},");
        sb.append("{\"id\":\"sec\",\"type\":\"SECTION_CONTAINER\",\"parentId\":null},");
        sb.append("{\"id\":\"grid\",\"type\":\"GRID_LAYOUT\",\"parentId\":\"sec\",\"childrenIds\":[");
        for (int i = 0; i < 13; i++) {
            if (i > 0) sb.append(",");
            sb.append("\"c").append(i).append("\"");
        }
        sb.append("]}");
        for (int i = 0; i < 13; i++) {
            sb.append(",{\"id\":\"c").append(i).append("\",\"type\":\"PRODUCT_CARD\",\"parentId\":\"grid\"}");
        }
        sb.append("]}");
        String layout = sb.toString();
        TopicPageService.AnalysisResult r = service.analyzeAndSaveDraft(
                "topic-layout", layout, false, "idem-layout", "orchestration-rule-v1.0.0");
        assertFalse(r.success());
        assertTrue(r.layoutConflicts().stream()
                .anyMatch(h -> "TOO_MANY_CHILDREN".equals(h.kind())));
        assertTrue(r.cannotSaveReason().contains("layoutErrors="));
    }

    /** 中文说明：草稿字节超过 MAX_DRAFT_BYTES 触发 DRAFT_TOO_LARGE。 */
    @Test
    void testDraftTooLarge() {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"ruleVersion\":\"orchestration-rule-v1.0.0\",\"components\":[");
        sb.append("{\"id\":\"h\",\"type\":\"PAGE_HEADER\",\"parentId\":null}");
        sb.append("],\"comment\":\"");
        while (sb.length() < 2 * 1024 * 1024) {
            sb.append("x");
        }
        sb.append("\"}");
        assertThrows(TopicPageException.class, () ->
                service.analyzeAndSaveDraft(
                        "topic-large", sb.toString(), false, "idem-large", "orchestration-rule-v1.0.0"));
    }

    /** 中文说明：批量部分失败——一条成功一条失败，返回 partialFailures 可索引。 */
    @Test
    void testBatchPartialFailure() {
        List<TopicPageApiRequest> items = List.of(
                new TopicPageApiRequest("ok", buildValidLayout(), false, "idem-ok", "orchestration-rule-v1.0.0"),
                new TopicPageApiRequest("bad", "not-json-garbage", false, "idem-bad", "orchestration-rule-v1.0.0"));
        TopicPageService.BatchResult br = service.analyzeBatch(items);
        assertNotNull(br.results().getFirst());
        assertTrue(br.results().getFirst().success());
        assertNull(br.results().get(1));
        assertEquals(1, br.partialFailures().size());
        assertEquals(1, br.partialFailures().getFirst().index());
        assertEquals("INVALID_FORMAT", br.partialFailures().getFirst().errorCode());
    }

    /** 中文说明：批量条数超限触发 SIZE_REJECTED。 */
    @Test
    void testBatchTooLarge() {
        List<TopicPageApiRequest> items = new ArrayList<>();
        for (int i = 0; i < 33; i++) {
            items.add(new TopicPageApiRequest("t" + i, buildValidLayout(), false, "i" + i, "orchestration-rule-v1.0.0"));
        }
        assertThrows(TopicPageException.class, () -> service.analyzeBatch(items));
    }

    /** 中文说明：幂等键相同返回已有草稿版本，不重复登记。 */
    @Test
    void testIdempotencyReturnsSameDraftVersion() {
        String layout = buildValidLayout();
        TopicPageService.AnalysisResult r1 = service.analyzeAndSaveDraft(
                "topic-idem", layout, false, "idem-same", "orchestration-rule-v1.0.0");
        TopicPageService.AnalysisResult r2 = service.analyzeAndSaveDraft(
                "topic-idem", layout, false, "idem-same", "orchestration-rule-v1.0.0");
        assertEquals(r1.draftVersion(), r2.draftVersion());
        assertEquals(r1.orchestrationDigest(), r2.orchestrationDigest());
    }

    /** 中文说明：规则版本不匹配触发 RULE_VERSION_MISMATCH。 */
    @Test
    void testRuleVersionMismatch() {
        String layout = "{"
                + "\"ruleVersion\":\"wrong-version-v9.9.9\","
                + "\"components\":["
                + "{\"id\":\"h\",\"type\":\"PAGE_HEADER\",\"parentId\":null}"
                + "]}";
        assertThrows(TopicPageException.class, () ->
                service.analyzeAndSaveDraft(
                        "topic-ver", layout, false, "idem-ver", "wrong-version-v9.9.9"));
    }

    /** 中文说明：组件类型表必选类型应包含 PAGE_HEADER。 */
    @Test
    void testComponentTypeTableStable() {
        assertTrue(ComponentTypeTable.requiredTypes().contains("PAGE_HEADER"));
        assertNotNull(ComponentTypeTable.typeOf("PRODUCT_CARD"));
        assertNull(ComponentTypeTable.typeOf("UNKNOWN_TYPE"));
        assertTrue(ComponentTypeTable.allTypes().size() >= 10);
    }

    /** 中文说明：依赖边去重——相同 (from,to) 重复出现仅保留一条。 */
    @Test
    void testDependencyEdgeDedup() {
        String layout = "{"
                + "\"ruleVersion\":\"orchestration-rule-v1.0.0\","
                + "\"components\":["
                + "{\"id\":\"h\",\"type\":\"PAGE_HEADER\",\"parentId\":null},"
                + "{\"id\":\"sec\",\"type\":\"SECTION_CONTAINER\",\"parentId\":null},"
                + "{\"id\":\"a\",\"type\":\"TEXT_BLOCK\",\"parentId\":\"sec\"},"
                + "{\"id\":\"b\",\"type\":\"IMAGE_BLOCK\",\"parentId\":\"sec\"}"
                + "],"
                + "\"dependencies\":["
                + "{\"from\":\"a\",\"to\":\"b\"},"
                + "{\"from\":\"a\",\"to\":\"b\"},"
                + "{\"from\":\"a\",\"to\":\"b\"}"
                + "]}";
        TopicPageService.AnalysisResult r = service.analyzeAndSaveDraft(
                "topic-dedup", layout, false, "idem-dedup", "orchestration-rule-v1.0.0");
        assertTrue(r.success());
        assertEquals(1, r.dependencyEdgeCount());
    }

    /** 中文说明：编排摘要确定性——相同组件与边，不同顺序，摘要应相同。 */
    @Test
    void testOrchestrationDigestDeterministic() {
        String layout1 = "{"
                + "\"ruleVersion\":\"orchestration-rule-v1.0.0\","
                + "\"components\":["
                + "{\"id\":\"h\",\"type\":\"PAGE_HEADER\",\"parentId\":null},"
                + "{\"id\":\"sec\",\"type\":\"SECTION_CONTAINER\",\"parentId\":null},"
                + "{\"id\":\"a\",\"type\":\"TEXT_BLOCK\",\"parentId\":\"sec\"},"
                + "{\"id\":\"b\",\"type\":\"IMAGE_BLOCK\",\"parentId\":\"sec\"}"
                + "],"
                + "\"dependencies\":["
                + "{\"from\":\"a\",\"to\":\"b\"}"
                + "]}";
        String layout2 = "{"
                + "\"ruleVersion\":\"orchestration-rule-v1.0.0\","
                + "\"components\":["
                + "{\"id\":\"b\",\"type\":\"IMAGE_BLOCK\",\"parentId\":\"sec\"},"
                + "{\"id\":\"a\",\"type\":\"TEXT_BLOCK\",\"parentId\":\"sec\"},"
                + "{\"id\":\"h\",\"type\":\"PAGE_HEADER\",\"parentId\":null},"
                + "{\"id\":\"sec\",\"type\":\"SECTION_CONTAINER\",\"parentId\":null}"
                + "],"
                + "\"dependencies\":["
                + "{\"from\":\"a\",\"to\":\"b\"}"
                + "]}";
        TopicPageService.AnalysisResult r1 = service.analyzeAndSaveDraft(
                "topic-det-1", layout1, false, "idem-det1", "orchestration-rule-v1.0.0");
        TopicPageService.AnalysisResult r2 = service.analyzeAndSaveDraft(
                "topic-det-2", layout2, false, "idem-det2", "orchestration-rule-v1.0.0");
        assertEquals(r1.orchestrationDigest(), r2.orchestrationDigest());
    }

    /** 中文说明：环 witness 去重——旋转等价的环仅记录一次。 */
    @Test
    void testCycleWitnessDedup() {
        String layout = "{"
                + "\"ruleVersion\":\"orchestration-rule-v1.0.0\","
                + "\"components\":["
                + "{\"id\":\"h\",\"type\":\"PAGE_HEADER\",\"parentId\":null},"
                + "{\"id\":\"sec\",\"type\":\"SECTION_CONTAINER\",\"parentId\":null},"
                + "{\"id\":\"a\",\"type\":\"TEXT_BLOCK\",\"parentId\":\"sec\"},"
                + "{\"id\":\"b\",\"type\":\"IMAGE_BLOCK\",\"parentId\":\"sec\"},"
                + "{\"id\":\"c\",\"type\":\"COUNT_DOWN\",\"parentId\":\"sec\"}"
                + "],"
                + "\"dependencies\":["
                + "{\"from\":\"a\",\"to\":\"b\"},"
                + "{\"from\":\"b\",\"to\":\"c\"},"
                + "{\"from\":\"c\",\"to\":\"a\"}"
                + "]}";
        TopicPageService.AnalysisResult r = service.analyzeAndSaveDraft(
                "topic-dedup-cycle", layout, false, "idem-dedup-cycle", "orchestration-rule-v1.0.0");
        assertEquals(1, r.cycleWitnesses().size());
    }

    private String buildValidLayout() {
        return "{"
                + "\"ruleVersion\":\"orchestration-rule-v1.0.0\","
                + "\"components\":["
                + "{\"id\":\"header-1\",\"type\":\"PAGE_HEADER\",\"parentId\":null},"
                + "{\"id\":\"sec-1\",\"type\":\"SECTION_CONTAINER\",\"parentId\":null},"
                + "{\"id\":\"text-1\",\"type\":\"TEXT_BLOCK\",\"parentId\":\"sec-1\"}"
                + "]}";
    }
}
