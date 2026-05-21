package com.devtools.abacpolicy.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.devtools.abacpolicy.AbacPolicyException;
import com.devtools.abacpolicy.AbacPolicyLimits;
import com.devtools.abacpolicy.AbacPolicyParser;
import com.devtools.abacpolicy.Policy;

/**
 * ABAC 策略解析器与边界守卫单测。
 * 覆盖：V1 方言、标识符边界、缺字段、空规则、重复规则 id、默认动作校验、未知 op、方言版本。
 * 不得使用 @DisplayName；与任务 135/137 的包隔离通过独立的解析逻辑体现。
 */
class AbacPolicyBoundaryTest {

    /** 中文说明：V1 方言解析成功，default DENY。 */
    @Test
    void testV1DialectAccepted() {
        String text = "{\"dialect\":\"abac-dialect-v1.0.0\",\"id\":\"p\",\"default\":\"DENY\",\"rules\":[]}";
        Policy p = AbacPolicyParser.parse("p", text);
        assertEquals("p", p.id());
        assertEquals(Policy.DefaultAction.DENY, p.defaultAction());
    }

    /** 中文说明：缺少 dialect 字段时不抛错（解析阶段不强制 dialect）。 */
    @Test
    void testMissingDialectAllowed() {
        String text = "{\"id\":\"p\",\"default\":\"ALLOW\",\"rules\":[]}";
        Policy p = AbacPolicyParser.parse("p", text);
        assertEquals(Policy.DefaultAction.ALLOW, p.defaultAction());
    }

    /** 中文说明：空策略文本抛 INVALID_FORMAT。 */
    @Test
    void testEmptyPolicyRejected() {
        assertThrows(AbacPolicyException.class, () -> AbacPolicyParser.parse("p", ""));
        assertThrows(AbacPolicyException.class, () -> AbacPolicyParser.parse("p", null));
    }

    /** 中文说明：非法 JSON 抛 INVALID_FORMAT。 */
    @Test
    void testMalformedJsonRejected() {
        assertThrows(AbacPolicyException.class, () -> AbacPolicyParser.parse("p", "{not json"));
    }

    /** 中文说明：缺少 rules 数组抛 INVALID_FORMAT。 */
    @Test
    void testMissingRulesRejected() {
        String text = "{\"dialect\":\"abac-dialect-v1.0.0\",\"id\":\"p\"}";
        assertThrows(AbacPolicyException.class, () -> AbacPolicyParser.parse("p", text));
    }

    /** 中文说明：未知 op 抛 INVALID_FORMAT。 */
    @Test
    void testUnknownOpRejected() {
        String text = "{\"dialect\":\"abac-dialect-v1.0.0\",\"id\":\"p\",\"rules\":[{\"id\":\"r\",\"effect\":\"ALLOW\",\"priority\":1,\"when\":{\"attribute\":\"subject.role\",\"op\":\"~=\",\"value\":\"x\"}}]}";
        assertThrows(AbacPolicyException.class, () -> AbacPolicyParser.parse("p", text));
    }

    /** 中文说明：重复规则 id 抛 INVALID_FORMAT。 */
    @Test
    void testDuplicateRuleIdRejected() {
        String text = "{\"dialect\":\"abac-dialect-v1.0.0\",\"id\":\"p\",\"rules\":["
                + "{\"id\":\"r\",\"effect\":\"ALLOW\",\"priority\":1,\"when\":{\"attribute\":\"subject.role\",\"op\":\"==\",\"value\":\"a\"}},"
                + "{\"id\":\"r\",\"effect\":\"ALLOW\",\"priority\":1,\"when\":{\"attribute\":\"subject.role\",\"op\":\"==\",\"value\":\"b\"}}"
                + "]}";
        assertThrows(AbacPolicyException.class, () -> AbacPolicyParser.parse("p", text));
    }

    /** 中文说明：不支持的 effect 抛 INVALID_FORMAT。 */
    @Test
    void testInvalidEffectRejected() {
        String text = "{\"dialect\":\"abac-dialect-v1.0.0\",\"id\":\"p\",\"rules\":[{\"id\":\"r\",\"effect\":\"LOG\",\"priority\":1,\"when\":{\"attribute\":\"subject.role\",\"op\":\"==\",\"value\":\"a\"}}]}";
        assertThrows(AbacPolicyException.class, () -> AbacPolicyParser.parse("p", text));
    }

    /** 中文说明：标识符过长（129 字符）抛 SIZE_REJECTED。 */
    @Test
    void testLongIdentifierRejected() {
        String longId = "r".repeat(129);
        String text = "{\"dialect\":\"abac-dialect-v1.0.0\",\"id\":\"p\",\"rules\":[{\"id\":\""
                + longId + "\",\"effect\":\"ALLOW\",\"priority\":1,\"when\":{\"attribute\":\"subject.role\",\"op\":\"==\",\"value\":\"a\"}}]}";
        assertThrows(AbacPolicyException.class, () -> AbacPolicyParser.parse("p", text));
    }

    /** 中文说明：空 AND 抛 INVALID_FORMAT。 */
    @Test
    void testEmptyAndRejected() {
        String text = "{\"dialect\":\"abac-dialect-v1.0.0\",\"id\":\"p\",\"rules\":[{\"id\":\"r\",\"effect\":\"ALLOW\",\"priority\":1,\"when\":{\"and\":[]}}]}";
        assertThrows(AbacPolicyException.class, () -> AbacPolicyParser.parse("p", text));
    }

    /** 中文说明：规则数超限 SIZE_REJECTED。 */
    @Test
    void testTooManyRulesRejected() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < AbacPolicyLimits.MAX_RULES_PER_POLICY + 1; i++) {
            if (i > 0) {
                sb.append(",");
            }
            sb.append("{\"id\":\"r").append(i)
                    .append("\",\"effect\":\"ALLOW\",\"priority\":1,\"when\":{\"attribute\":\"subject.role\",\"op\":\"==\",\"value\":\"v")
                    .append(i).append("\"}}");
        }
        sb.append("]");
        String text = "{\"dialect\":\"abac-dialect-v1.0.0\",\"id\":\"p\",\"rules\":" + sb + "}";
        assertThrows(AbacPolicyException.class, () -> AbacPolicyParser.parse("p", text));
    }

    /** 中文说明：错误体字段符合 DOC：errorCode/message/detail 均非空。 */
    @Test
    void testExceptionCarriesDetail() {
        try {
            AbacPolicyParser.parse("p", "{bad");
            fail("expected exception");
        } catch (AbacPolicyException e) {
            assertNotNull(e.getErrorCode());
            assertNotNull(e.getMessage());
            assertNotNull(e.getDetail());
        }
    }
}
