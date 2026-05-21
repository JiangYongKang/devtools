package com.devtools.abacpolicy.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.abacpolicy.AbacPolicyException;
import com.devtools.abacpolicy.AbacPolicyParser;
import com.devtools.abacpolicy.AbacPolicyService;
import com.devtools.abacpolicy.AttributeTypeTable;
import com.devtools.abacpolicy.Condition;
import com.devtools.abacpolicy.Policy;
import com.devtools.abacpolicy.Rule;

/**
 * ABAC 策略服务核心单测。
 * 覆盖：可读性评分、互斥冲突、包含关系、不可达规则、语法失败、节点超限、批量部分失败。
 * 禁止使用 @DisplayName。
 * 与任务 135 RBAC、137 OAuth2 scope 差异在注释中重申，不得跨包调用。
 */
class AbacPolicyServiceTest {

    private final AbacPolicyService service = new AbacPolicyService();

    /** 中文说明：构造典型单 ALLOW 策略，验证可读性评分返回正值与无冲突。 */
    @Test
    void testReadabilityScorePositive() {
        String text = "{"
                + "\"dialect\":\"abac-dialect-v1.0.0\","
                + "\"id\":\"p1\","
                + "\"default\":\"DENY\","
                + "\"rules\":[{\"id\":\"r1\",\"effect\":\"ALLOW\",\"priority\":10,"
                + "\"when\":{\"attribute\":\"subject.role\",\"op\":\"==\",\"value\":\"admin\"}}]"
                + "}";
        AbacPolicyService.AnalysisResult r = service.analyze("p1", text, false);
        assertTrue(r.success());
        assertTrue(r.readabilityScore() > 0);
        assertEquals("DENY", r.defaultAction());
        assertEquals(1, r.ruleCount());
    }

    /** 中文说明：两条同 condition 同 effect 同 priority 的重复规则，触发 SUBSUMED WARNING。 */
    @Test
    void testDuplicateRuleDetected() {
        String text = "{"
                + "\"dialect\":\"abac-dialect-v1.0.0\","
                + "\"id\":\"p2\","
                + "\"default\":\"DENY\","
                + "\"rules\":["
                + "{\"id\":\"r1\",\"effect\":\"ALLOW\",\"priority\":5,\"when\":{\"attribute\":\"subject.role\",\"op\":\"==\",\"value\":\"admin\"}},"
                + "{\"id\":\"r2\",\"effect\":\"ALLOW\",\"priority\":5,\"when\":{\"attribute\":\"subject.role\",\"op\":\"==\",\"value\":\"admin\"}}"
                + "]}";
        AbacPolicyService.AnalysisResult r = service.analyze("p2", text, false);
        assertEquals(1, r.conflicts().size());
        assertEquals("SUBSUMED", r.conflicts().getFirst().kind());
        assertEquals("WARNING", r.conflicts().getFirst().severity());
    }

    /** 中文说明：同 condition 不同 effect 触发 MUTEX ERROR 冲突；failOnConflict=true 时抛异常。 */
    @Test
    void testMutexConflictDetectedAndBlocked() {
        String text = "{"
                + "\"dialect\":\"abac-dialect-v1.0.0\","
                + "\"id\":\"p3\","
                + "\"default\":\"DENY\","
                + "\"rules\":["
                + "{\"id\":\"r1\",\"effect\":\"ALLOW\",\"priority\":10,\"when\":{\"attribute\":\"subject.role\",\"op\":\"==\",\"value\":\"admin\"}},"
                + "{\"id\":\"r2\",\"effect\":\"DENY\",\"priority\":10,\"when\":{\"attribute\":\"subject.role\",\"op\":\"==\",\"value\":\"admin\"}}"
                + "]}";
        AbacPolicyService.AnalysisResult r = service.analyze("p3", text, false);
        assertFalse(r.success());
        assertEquals(1, r.conflicts().size());
        assertEquals("MUTEX", r.conflicts().getFirst().kind());
        assertEquals("ERROR", r.conflicts().getFirst().severity());
        assertThrows(AbacPolicyException.class,
                () -> service.analyze("p3", text, true));
    }

    /** 中文说明：包含关系——高优先级 + 宽范围完全覆盖低优先级窄范围，触发 SUBSUMES。 */
    @Test
    void testSubsumesCoverageHint() {
        String text = "{"
                + "\"dialect\":\"abac-dialect-v1.0.0\","
                + "\"id\":\"p4\","
                + "\"default\":\"DENY\","
                + "\"rules\":["
                + "{\"id\":\"wide\",\"effect\":\"ALLOW\",\"priority\":20,\"when\":{\"attribute\":\"subject.clearance\",\"op\":\">=\",\"value\":\"5\"}},"
                + "{\"id\":\"narrow\",\"effect\":\"ALLOW\",\"priority\":5,\"when\":{\"attribute\":\"subject.clearance\",\"op\":\">=\",\"value\":\"10\"}}"
                + "]}";
        AbacPolicyService.AnalysisResult r = service.analyze("p4", text, false);
        assertTrue(r.coverageHints().stream().anyMatch(h -> "SUBSUMES".equals(h.kind())));
        assertTrue(r.unreachableRules().contains("wide") || r.unreachableRules().contains("narrow"));
    }

    /** 中文说明：不可达规则——被更高优先级同 effect 同 condition 完全覆盖。 */
    @Test
    void testUnreachableRuleDetected() {
        String text = "{"
                + "\"dialect\":\"abac-dialect-v1.0.0\","
                + "\"id\":\"p5\","
                + "\"default\":\"DENY\","
                + "\"rules\":["
                + "{\"id\":\"r1\",\"effect\":\"ALLOW\",\"priority\":20,\"when\":{\"attribute\":\"subject.role\",\"op\":\"==\",\"value\":\"admin\"}},"
                + "{\"id\":\"r2\",\"effect\":\"ALLOW\",\"priority\":5,\"when\":{\"attribute\":\"subject.role\",\"op\":\"==\",\"value\":\"admin\"}}"
                + "]}";
        AbacPolicyService.AnalysisResult r = service.analyze("p5", text, false);
        assertTrue(r.unreachableRules().contains("r2"));
    }

    /** 中文说明：语法失败——非法 JSON 抛 INVALID_FORMAT。 */
    @Test
    void testInvalidJson() {
        assertThrows(AbacPolicyException.class,
                () -> service.analyze("p6", "not-json {", false));
    }

    /** 中文说明：方言版本不匹配抛 INVALID_FORMAT。 */
    @Test
    void testUnsupportedDialectVersion() {
        String text = "{"
                + "\"dialect\":\"abac-dialect-v9.9.9\","
                + "\"id\":\"p7\","
                + "\"rules\":[]"
                + "}";
        assertThrows(AbacPolicyException.class,
                () -> service.analyze("p7", text, false));
    }

    /** 中文说明：未知 attribute 触发 UNKNOWN_ATTRIBUTE 诊断（ERROR 级别）。 */
    @Test
    void testUnknownAttributeDiagnostic() {
        String text = "{"
                + "\"dialect\":\"abac-dialect-v1.0.0\","
                + "\"id\":\"p8\","
                + "\"default\":\"DENY\","
                + "\"rules\":[{\"id\":\"r1\",\"effect\":\"ALLOW\",\"priority\":1,"
                + "\"when\":{\"attribute\":\"subject.unknown\",\"op\":\"==\",\"value\":\"x\"}}]"
                + "}";
        AbacPolicyService.AnalysisResult r = service.analyze("p8", text, false);
        assertTrue(r.diagnostics().stream().anyMatch(d -> "UNKNOWN_ATTRIBUTE".equals(d.code())));
    }

    /** 中文说明：STRING 属性使用方向型 op 触发 TYPE_MISMATCH。 */
    @Test
    void testStringDirectionalMismatch() {
        String text = "{"
                + "\"dialect\":\"abac-dialect-v1.0.0\","
                + "\"id\":\"p9\","
                + "\"default\":\"DENY\","
                + "\"rules\":[{\"id\":\"r1\",\"effect\":\"ALLOW\",\"priority\":1,"
                + "\"when\":{\"attribute\":\"subject.role\",\"op\":\">\",\"value\":\"admin\"}}]"
                + "}";
        AbacPolicyService.AnalysisResult r = service.analyze("p9", text, false);
        assertTrue(r.diagnostics().stream().anyMatch(d -> "TYPE_MISMATCH".equals(d.code())));
    }

    /** 中文说明：节点超限——通过解析 JSON 构造超大 AND 列表触发 SIZE_REJECTED。 */
    @Test
    void testTooManyNodes() {
        // 构造超大 AND 列表以超过 MAX_NODES_PER_POLICY，解析阶段在 Parser 中校验
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < 8193; i++) {
            if (i > 0) {
                sb.append(",");
            }
            sb.append("{\"attribute\":\"subject.role\",\"op\":\"==\",\"value\":\"v").append(i).append("\"}");
        }
        sb.append("]");
        String manyAnds = "{"
                + "\"dialect\":\"abac-dialect-v1.0.0\","
                + "\"id\":\"big\","
                + "\"default\":\"DENY\","
                + "\"rules\":[{\"id\":\"r\",\"effect\":\"ALLOW\",\"priority\":1,\"when\":{\"and\":"
                + sb + "}}]}";
        assertThrows(AbacPolicyException.class,
                () -> service.analyze("big", manyAnds, false));
    }

    /** 中文说明：缺失默认动作触发 MISSING_DEFAULT WARNING。 */
    @Test
    void testMissingDefaultWarning() {
        String text = "{"
                + "\"dialect\":\"abac-dialect-v1.0.0\","
                + "\"id\":\"p10\","
                + "\"rules\":[{\"id\":\"r1\",\"effect\":\"ALLOW\",\"priority\":1,"
                + "\"when\":{\"attribute\":\"subject.role\",\"op\":\"==\",\"value\":\"admin\"}}]"
                + "}";
        AbacPolicyService.AnalysisResult r = service.analyze("p10", text, false);
        assertTrue(r.diagnostics().stream().anyMatch(d -> "MISSING_DEFAULT".equals(d.code())));
        assertTrue(r.readabilityScore() < 100);
    }

    /** 中文说明：嵌套 NOT 构造触发 UNSUPPORTED_CONSTRUCT。 */
    @Test
    void testUnsupportedConstructNot() {
        String text = "{"
                + "\"dialect\":\"abac-dialect-v1.0.0\","
                + "\"id\":\"p11\","
                + "\"default\":\"DENY\","
                + "\"rules\":[{\"id\":\"r1\",\"effect\":\"ALLOW\",\"priority\":1,"
                + "\"when\":{\"not\":{\"attribute\":\"subject.role\",\"op\":\"==\",\"value\":\"x\"}}}]"
                + "}";
        assertThrows(AbacPolicyException.class,
                () -> service.analyze("p11", text, false));
    }

    /** 中文说明：批量部分失败——一条成功一条失败，返回 partialFailures。 */
    @Test
    void testBatchPartialFailure() {
        List<com.devtools.abacpolicy.AbacPolicyApiRequest> items = List.of(
                new com.devtools.abacpolicy.AbacPolicyApiRequest("ok",
                        "{\"dialect\":\"abac-dialect-v1.0.0\",\"id\":\"ok\",\"default\":\"DENY\","
                                + "\"rules\":[{\"id\":\"r1\",\"effect\":\"ALLOW\",\"priority\":1,"
                                + "\"when\":{\"attribute\":\"subject.role\",\"op\":\"==\",\"value\":\"admin\"}}]}",
                        false),
                new com.devtools.abacpolicy.AbacPolicyApiRequest("bad", "garbage", false));
        AbacPolicyService.BatchResult br = service.analyzeBatch(items);
        assertNotNull(br.results().getFirst());
        assertNull(br.results().get(1));
        assertEquals(1, br.partialFailures().size());
        assertEquals(1, br.partialFailures().getFirst().index());
    }

    /** 中文说明：恶意嵌套条件（深度超限）被拒绝。 */
    @Test
    void testDeeplyNestedRejected() {
        StringBuilder inner = new StringBuilder();
        inner.append("{\"attribute\":\"subject.role\",\"op\":\"==\",\"value\":\"x\"}");
        for (int i = 0; i < 40; i++) {
            inner = new StringBuilder("{\"and\":[").append(inner).append("]}");
        }
        String text = "{"
                + "\"dialect\":\"abac-dialect-v1.0.0\","
                + "\"id\":\"deep\","
                + "\"default\":\"DENY\","
                + "\"rules\":[{\"id\":\"r1\",\"effect\":\"ALLOW\",\"priority\":1,\"when\":"
                + inner + "}]"
                + "}";
        assertThrows(AbacPolicyException.class,
                () -> service.analyze("deep", text, false));
    }

    /** 中文说明：属性类型表不应被修改；回归性检测关键属性存在。 */
    @Test
    void testAttributeTypeTableStable() {
        assertNotNull(AttributeTypeTable.typeOf("subject.role"));
        assertEquals(AttributeTypeTable.AttributeType.STRING, AttributeTypeTable.typeOf("subject.role"));
        assertEquals(AttributeTypeTable.AttributeType.NUMERIC, AttributeTypeTable.typeOf("subject.clearance"));
        assertNull(AttributeTypeTable.typeOf("unknown.attr"));
    }

    /** 中文说明：Parser 解析后节点数统计正确。 */
    @Test
    void testParserNodeCount() {
        String text = "{"
                + "\"dialect\":\"abac-dialect-v1.0.0\","
                + "\"id\":\"p\",\"default\":\"DENY\","
                + "\"rules\":[{\"id\":\"r\",\"effect\":\"ALLOW\",\"priority\":1,"
                + "\"when\":{\"and\":["
                + "{\"attribute\":\"subject.role\",\"op\":\"==\",\"value\":\"admin\"},"
                + "{\"attribute\":\"resource.type\",\"op\":\"==\",\"value\":\"doc\"}"
                + "]}}]}";
        Policy p = AbacPolicyParser.parse("p", text);
        assertEquals(3, p.totalNodes()); // and(1) + leaf(1) + leaf(1)
        assertEquals(2, p.maxDepth());
    }

    /** 中文说明：批量条数超限 SIZE_REJECTED。 */
    @Test
    void testBatchTooLarge() {
        List<com.devtools.abacpolicy.AbacPolicyApiRequest> items = new ArrayList<>();
        for (int i = 0; i < 33; i++) {
            items.add(new com.devtools.abacpolicy.AbacPolicyApiRequest("p" + i,
                    "{\"dialect\":\"abac-dialect-v1.0.0\",\"id\":\"p\",\"default\":\"DENY\",\"rules\":[]}",
                    false));
        }
        assertThrows(AbacPolicyException.class, () -> service.analyzeBatch(items));
    }
}
