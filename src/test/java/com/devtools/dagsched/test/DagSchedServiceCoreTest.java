package com.devtools.dagsched.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.devtools.dagsched.DagSchedApiRequest;
import com.devtools.dagsched.DagSchedException;
import com.devtools.dagsched.DagSchedLimits;
import com.devtools.dagsched.DagSchedService;

/**
 * DAG 调度服务核心单测。
 * 覆盖：无环分层、环 witness、非法节点、关键路径占位、体量截断、批量部分失败。
 * 禁止使用 @DisplayName。
 * 单测构造环与并列依赖样例，不得以仅链式依赖跳过环检测用例。
 */
class DagSchedServiceCoreTest {

    private final DagSchedService service = new DagSchedService();

    /** 中文说明：典型无环 DAG 拓扑分层验证——链式依赖 a>>b>>c。 */
    @Test
    void testChainDagTopoTiers() {
        String depText = "a >> b >> c";
        DagSchedService.AnalysisResult r = service.analyze("dag1", depText, null, false);
        assertTrue(r.success());
        assertFalse(r.hasCycle());
        assertEquals(3, r.nodeCount());
        assertEquals(2, r.edgeCount());
        assertEquals(3, r.tierCount());
        assertEquals(1, r.topoTiers().get(0).nodeNames().size());
        assertEquals("a", r.topoTiers().get(0).nodeNames().get(0));
        assertEquals("b", r.topoTiers().get(1).nodeNames().get(0));
        assertEquals("c", r.topoTiers().get(2).nodeNames().get(0));
    }

    /** 中文说明：并列依赖拓扑分层——a,b>>c，a 和 b 在同一层。 */
    @Test
    void testParallelDagTopoTiers() {
        String depText = "a, b >> c";
        DagSchedService.AnalysisResult r = service.analyze("dag2", depText, null, false);
        assertTrue(r.success());
        assertEquals(3, r.nodeCount());
        assertEquals(2, r.edgeCount());
        assertEquals(2, r.tierCount());
        assertEquals(2, r.topoTiers().get(0).nodeNames().size());
        assertEquals("a", r.topoTiers().get(0).nodeNames().get(0));
        assertEquals("b", r.topoTiers().get(0).nodeNames().get(1));
        assertEquals("c", r.topoTiers().get(1).nodeNames().get(0));
    }

    /** 中文说明：扇出并列依赖拓扑分层——a>>b,c，b 和 c 在同一层。 */
    @Test
    void testFanOutDagTopoTiers() {
        String depText = "a >> b, c";
        DagSchedService.AnalysisResult r = service.analyze("dag3", depText, null, false);
        assertTrue(r.success());
        assertEquals(3, r.nodeCount());
        assertEquals(2, r.edgeCount());
        assertEquals(2, r.tierCount());
        assertEquals("a", r.topoTiers().get(0).nodeNames().get(0));
        assertEquals(2, r.topoTiers().get(1).nodeNames().size());
        assertEquals("b", r.topoTiers().get(1).nodeNames().get(0));
        assertEquals("c", r.topoTiers().get(1).nodeNames().get(1));
    }

    /** 中文说明：环检测——a>>b>>c>>a 构造环，返回 witness 路径。 */
    @Test
    void testCycleDetectionWitness() {
        String depText = "a >> b\nb >> c\nc >> a";
        DagSchedService.AnalysisResult r = service.analyze("dag4", depText, null, false);
        assertFalse(r.success());
        assertTrue(r.hasCycle());
        assertNotNull(r.cycleWitness());
        assertNotNull(r.cycleWitness().cyclePath());
        assertTrue(r.cycleWitness().cyclePath().size() >= 3);
        String first = r.cycleWitness().cyclePath().get(0);
        String last = r.cycleWitness().cyclePath().get(r.cycleWitness().cyclePath().size() - 1);
        assertEquals(first, last);
    }

    /** 中文说明：环检测阻断——failOnCycle=true 时遇环抛 CYCLE_DETECTED 异常。 */
    @Test
    void testCycleDetectionFailOnCycle() {
        String depText = "a >> b\nb >> c\nc >> a";
        DagSchedException ex = assertThrows(DagSchedException.class,
                () -> service.analyze("dag5", depText, null, true));
        assertEquals(DagSchedException.ErrorCode.CYCLE_DETECTED, ex.getErrorCode());
        assertTrue(ex.getDetail().contains("cyclePath="));
    }

    /** 中文说明：自环检测——a>>a 构造自环，返回 witness。 */
    @Test
    void testSelfCycleDetection() {
        String depText = "a >> a";
        DagSchedService.AnalysisResult r = service.analyze("dag6", depText, null, false);
        assertTrue(r.hasCycle());
        assertNotNull(r.cycleWitness());
    }

    /** 中文说明：关键路径占位——链式依赖默认时长累加验证。 */
    @Test
    void testCriticalPathPlaceholder() {
        String depText = "a >> b >> c";
        DagSchedService.AnalysisResult r = service.analyze("dag7", depText, null, false);
        assertNotNull(r.criticalPath());
        assertEquals(3, r.criticalPath().nodeNames().size());
        assertEquals("a", r.criticalPath().nodeNames().get(0));
        assertEquals("c", r.criticalPath().nodeNames().get(2));
        assertEquals(DagSchedLimits.DEFAULT_DURATION_MINUTES * 3,
                r.criticalPath().totalDurationMinutes());
        assertFalse(r.criticalPath().durationInjected());
    }

    /** 中文说明：关键路径时长注入——调用方指定各节点时长。 */
    @Test
    void testCriticalPathDurationInjected() {
        String depText = "a >> b >> c";
        Map<String, Integer> durations = new HashMap<>();
        durations.put("a", 10);
        durations.put("b", 20);
        durations.put("c", 30);
        DagSchedService.AnalysisResult r = service.analyze("dag8", depText, durations, false);
        assertNotNull(r.criticalPath());
        assertTrue(r.criticalPath().durationInjected());
        assertEquals(60, r.criticalPath().totalDurationMinutes());
    }

    /** 中文说明：非法节点名称检测——以数字开头的节点名被拒绝。 */
    @Test
    void testIllegalNodeNameDetection() {
        String depText = "1invalid >> task_b";
        DagSchedService.AnalysisResult r = service.analyze("dag9", depText, null, false);
        assertFalse(r.success());
        assertEquals(1, r.illegalRefs().size());
        assertEquals("1invalid", r.illegalRefs().get(0).missingNode());
    }

    /** 中文说明：空 DAG 返回显式空态码——emptyDag=true 且 topoTiers 为空。 */
    @Test
    void testEmptyDagExplicitEmptyCode() {
        String depText = "";
        DagSchedService.AnalysisResult r = service.analyze("dag10", depText, null, false);
        assertTrue(r.success());
        assertTrue(r.emptyDag());
        assertTrue(r.topoTiers().isEmpty());
        assertEquals(0, r.nodeCount());
        assertEquals(0, r.edgeCount());
    }

    /** 中文说明：注释行跳过解析——# 或 // 开头的行不解析。 */
    @Test
    void testCommentLinesSkipped() {
        String depText = "# this is a comment\n// another comment\na >> b";
        DagSchedService.AnalysisResult r = service.analyze("dag11", depText, null, false);
        assertTrue(r.success());
        assertEquals(2, r.nodeCount());
        assertEquals(1, r.edgeCount());
    }

    /** 中文说明：边去重——重复声明 a>>b 只计一条边。 */
    @Test
    void testEdgeDeduplication() {
        String depText = "a >> b\na >> b\na >> b";
        DagSchedService.AnalysisResult r = service.analyze("dag12", depText, null, false);
        assertTrue(r.success());
        assertEquals(2, r.nodeCount());
        assertEquals(1, r.edgeCount());
    }

    /** 中文说明：节点数超限抛 SIZE_REJECTED（超过 MAX_NODES=5000）。 */
    @Test
    void testTooManyNodesRejected() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 5001; i++) {
            if (i > 0) {
                sb.append("n").append(i - 1).append(" >> n").append(i).append("\n");
            }
        }
        String depText = sb.toString();
        DagSchedException ex = assertThrows(DagSchedException.class,
                () -> service.analyze("bigdag", depText, null, false));
        assertEquals(DagSchedException.ErrorCode.SIZE_REJECTED, ex.getErrorCode());
    }

    /** 中文说明：批量部分失败——一条成功一条失败，返回 partialFailures。 */
    @Test
    void testBatchPartialFailure() {
        List<DagSchedApiRequest> items = List.of(
                new DagSchedApiRequest("ok", "a >> b", null, false, false),
                new DagSchedApiRequest("bad", "no-operator-here", null, false, false));
        DagSchedService.BatchResult br = service.analyzeBatch(items);
        assertNotNull(br.results().get(0));
        assertNull(br.results().get(1));
        assertEquals(1, br.partialFailures().size());
        assertEquals(1, br.partialFailures().get(0).index());
        assertEquals(DagSchedException.ErrorCode.INVALID_DEP_SYNTAX.name(),
                br.partialFailures().get(0).errorCode());
    }

    /** 中文说明：批量条数超限 SIZE_REJECTED。 */
    @Test
    void testBatchTooLarge() {
        List<DagSchedApiRequest> items = new ArrayList<>();
        for (int i = 0; i < 33; i++) {
            items.add(new DagSchedApiRequest("dag" + i, "a >> b", null, false, false));
        }
        assertThrows(DagSchedException.class, () -> service.analyzeBatch(items));
    }

    /** 中文说明：并列稳定排序键验证——同层节点按字典序排列。 */
    @Test
    void testTieBreakerLexicographical() {
        String depText = "z, a, m, b >> end";
        DagSchedService.AnalysisResult r = service.analyze("dag13", depText, null, false);
        assertTrue(r.success());
        assertEquals("a", r.topoTiers().get(0).nodeNames().get(0));
        assertEquals("b", r.topoTiers().get(0).nodeNames().get(1));
        assertEquals("m", r.topoTiers().get(0).nodeNames().get(2));
        assertEquals("z", r.topoTiers().get(0).nodeNames().get(3));
        assertEquals(DagSchedLimits.TIE_BREAKER_KEY, r.tieBreakerKey());
    }

    /** 中文说明：复杂 DAG 拓扑分层——多层并列依赖。 */
    @Test
    void testComplexDagTiers() {
        String depText = "a >> c\na >> d\nb >> c\nb >> d\nc >> e\nd >> e";
        DagSchedService.AnalysisResult r = service.analyze("dag14", depText, null, false);
        assertTrue(r.success());
        assertEquals(5, r.nodeCount());
        assertEquals(6, r.edgeCount());
        assertEquals(3, r.tierCount());
        assertEquals(2, r.topoTiers().get(0).nodeNames().size());
        assertEquals(2, r.topoTiers().get(1).nodeNames().size());
        assertEquals(1, r.topoTiers().get(2).nodeNames().size());
    }
}
