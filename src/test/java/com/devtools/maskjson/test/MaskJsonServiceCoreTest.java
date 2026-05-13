package com.devtools.maskjson.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.maskjson.MaskJsonException;
import com.devtools.maskjson.MaskJsonResult;
import com.devtools.maskjson.MaskJsonService;
import com.devtools.maskjson.MaskingRuleConfig;
import com.devtools.maskjson.MaskingStrategy;
import com.devtools.maskjson.ValueShape;

class MaskJsonServiceCoreTest {

    private MaskJsonService service;

    @BeforeEach
    void setUp() {
        service = new MaskJsonService();
    }

    @Test
    void testNestedKeyMaskingWithPathPattern() {
        Map<String, Object> input = new LinkedHashMap<>();
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("name", "张三");
        user.put("phone", "13900139000");
        user.put("email", "zhangsan@test.com");
        input.put("user", user);
        Map<String, Object> order = new LinkedHashMap<>();
        order.put("orderId", "ORD-001");
        order.put("contactPhone", "13800138000");
        input.put("order", order);

        List<MaskingRuleConfig> rules = List.of(
                MaskingRuleConfig.builder()
                        .keyName("phone")
                        .pathPattern("user")
                        .strategy(MaskingStrategy.KEEP_PREFIX_SUFFIX)
                        .prefixLength(3)
                        .suffixLength(4)
                        .build()
        );

        MaskJsonResult result = service.maskJson(input, rules, List.of(), 10, 1000, 1048576);

        assertNotNull(result);
        assertTrue(result.maskedJsonString().contains("\"phone\":\"139****9000\""));
        assertTrue(result.maskedJsonString().contains("\"contactPhone\":\"13800138000\""));
        assertEquals(1, result.maskedFieldCount());
    }

    @Test
    void testArrayWildcardMasking() {
        Map<String, Object> input = new LinkedHashMap<>();
        List<Map<String, Object>> users = Arrays.asList(
                createUser("u001", "13900000001"),
                createUser("u002", "13900000002"),
                createUser("u003", "13900000003")
        );
        input.put("users", users);

        List<MaskingRuleConfig> rules = List.of(
                MaskingRuleConfig.builder()
                        .keyName("phone")
                        .pathPattern("users.*")
                        .strategy(MaskingStrategy.FULL_MASK)
                        .maskPlaceholder("****")
                        .build()
        );

        MaskJsonResult result = service.maskJson(input, rules, List.of(), 10, 1000, 1048576);

        assertNotNull(result);
        assertTrue(result.maskedJsonString().contains("\"phone\":\"****\""));
        assertEquals(3, result.maskedFieldCount());
    }

    @Test
    void testWhitelistTakesPrecedence() {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("userId", "U123");
        input.put("phone", "13900139000");
        input.put("email", "test@example.com");

        List<MaskingRuleConfig> rules = List.of(
                MaskingRuleConfig.builder()
                        .keyName("phone")
                        .strategy(MaskingStrategy.FULL_MASK)
                        .build(),
                MaskingRuleConfig.builder()
                        .keyName("userId")
                        .strategy(MaskingStrategy.IRREVERSIBLE_HASH)
                        .salt("salt123")
                        .irreversible(true)
                        .build()
        );

        List<String> whitelist = List.of("phone");

        MaskJsonResult result = service.maskJson(input, rules, whitelist, 10, 1000, 1048576);

        assertNotNull(result);
        assertTrue(result.maskedJsonString().contains("\"phone\":\"13900139000\""));
        assertEquals(1, result.maskedFieldCount());
    }

    @Test
    void testRuleConflictThrowsException() {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("phone", "13900139000");

        List<MaskingRuleConfig> rules = List.of(
                MaskingRuleConfig.builder()
                        .keyName("phone")
                        .strategy(MaskingStrategy.KEEP_PREFIX_SUFFIX)
                        .build(),
                MaskingRuleConfig.builder()
                        .keyName("phone")
                        .strategy(MaskingStrategy.FULL_MASK)
                        .build()
        );

        MaskJsonException thrown = assertThrows(MaskJsonException.class,
                () -> service.maskJson(input, rules, List.of(), 10, 1000, 1048576));

        assertEquals("RULE_CONFLICT", thrown.getErrorCode());
        assertEquals("phone", thrown.getConflictingKey());
    }

    @Test
    void testDepthExceededThrowsException() {
        Map<String, Object> input = new LinkedHashMap<>();
        Map<String, Object> level1 = new LinkedHashMap<>();
        Map<String, Object> level2 = new LinkedHashMap<>();
        Map<String, Object> level3 = new LinkedHashMap<>();
        level3.put("key", "value");
        level2.put("nested", level3);
        level1.put("nested", level2);
        input.put("root", level1);

        List<MaskingRuleConfig> rules = List.of();

        MaskJsonException thrown = assertThrows(MaskJsonException.class,
                () -> service.maskJson(input, rules, List.of(), 2, 1000, 1048576));

        assertEquals("DEPTH_EXCEEDED", thrown.getErrorCode());
    }

    @Test
    void testNodeCountExceededThrowsException() {
        Map<String, Object> input = new LinkedHashMap<>();
        for (int i = 0; i < 5; i++) {
            input.put("field" + i, "value" + i);
        }

        List<MaskingRuleConfig> rules = List.of();

        MaskJsonException thrown = assertThrows(MaskJsonException.class,
                () -> service.maskJson(input, rules, List.of(), 10, 3, 1048576));

        assertEquals("NODE_COUNT_EXCEEDED", thrown.getErrorCode());
    }

    @Test
    void testIrreversibleMismatchThrowsException() {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("key", "value");

        List<MaskingRuleConfig> rules = List.of(
                MaskingRuleConfig.builder()
                        .keyName("key")
                        .strategy(MaskingStrategy.REVERSIBLE_HASH)
                        .salt("salt123")
                        .irreversible(true)
                        .build()
        );

        MaskJsonException thrown = assertThrows(MaskJsonException.class,
                () -> service.maskJson(input, rules, List.of(), 10, 1000, 1048576));

        assertEquals("IRREVERSIBLE_MISMATCH", thrown.getErrorCode());
    }

    @Test
    void testValueShapePhoneMatching() {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("field1", "13900139000");
        input.put("field2", "not-a-phone");

        List<MaskingRuleConfig> rules = List.of(
                MaskingRuleConfig.builder()
                        .valueShape(ValueShape.PHONE)
                        .strategy(MaskingStrategy.FULL_MASK)
                        .maskPlaceholder("***PHONE***")
                        .build()
        );

        MaskJsonResult result = service.maskJson(input, rules, List.of(), 10, 1000, 1048576);

        assertNotNull(result);
        assertTrue(result.maskedJsonString().contains("\"field1\":\"***PHONE***\""));
        assertTrue(result.maskedJsonString().contains("\"field2\":\"not-a-phone\""));
        assertEquals(1, result.maskedFieldCount());
    }

    @Test
    void testHashDeterministic() {
        Map<String, Object> input1 = new LinkedHashMap<>();
        input1.put("deviceId", "device-001");
        input1.put("userId", "user-001");

        Map<String, Object> input2 = new LinkedHashMap<>();
        input2.put("userId", "user-001");
        input2.put("deviceId", "device-001");

        List<MaskingRuleConfig> rules = List.of(
                MaskingRuleConfig.builder()
                        .keyName("deviceId")
                        .strategy(MaskingStrategy.IRREVERSIBLE_HASH)
                        .salt("fixed-salt")
                        .irreversible(true)
                        .build()
        );

        MaskJsonResult result1 = service.maskJson(input1, rules, List.of(), 10, 1000, 1048576);
        MaskJsonResult result2 = service.maskJson(input2, rules, List.of(), 10, 1000, 1048576);

        assertEquals(result1.maskedJsonString(), result2.maskedJsonString());
    }

    private Map<String, Object> createUser(String userId, String phone) {
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("userId", userId);
        user.put("phone", phone);
        return user;
    }
}
