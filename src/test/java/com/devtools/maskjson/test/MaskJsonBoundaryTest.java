package com.devtools.maskjson.test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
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

class MaskJsonBoundaryTest {

    private MaskJsonService service;

    @BeforeEach
    void setUp() {
        service = new MaskJsonService();
    }

    @Test
    void testLargeNodeCountWithinLimit() {
        Map<String, Object> input = new LinkedHashMap<>();
        List<Object> largeArray = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", i);
            item.put("name", "item-" + i);
            largeArray.add(item);
        }
        input.put("items", largeArray);

        List<MaskingRuleConfig> rules = List.of(
                MaskingRuleConfig.builder()
                        .keyName("name")
                        .pathPattern("items.*")
                        .strategy(MaskingStrategy.FULL_MASK)
                        .build()
        );

        MaskJsonResult result = assertDoesNotThrow(() -> 
                service.maskJson(input, rules, List.of(), 10, 500, 1048576));
        assertEquals(100, result.maskedFieldCount());
    }

    @Test
    void testMaxPrefixSuffixLengthExceededThrows() {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("field", "test-value");

        List<MaskingRuleConfig> rules = List.of(
                MaskingRuleConfig.builder()
                        .keyName("field")
                        .strategy(MaskingStrategy.KEEP_PREFIX_SUFFIX)
                        .prefixLength(100)
                        .build()
        );

        MaskJsonException thrown = assertThrows(MaskJsonException.class,
                () -> service.maskJson(input, rules, List.of(), 10, 1000, 1048576));
        assertEquals("INVALID_RULE", thrown.getErrorCode());
    }

    @Test
    void testReversibleHashWithoutSaltThrows() {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("field", "value");

        List<MaskingRuleConfig> rules = List.of(
                MaskingRuleConfig.builder()
                        .keyName("field")
                        .strategy(MaskingStrategy.REVERSIBLE_HASH)
                        .irreversible(false)
                        .build()
        );

        MaskJsonException thrown = assertThrows(MaskJsonException.class,
                () -> service.maskJson(input, rules, List.of(), 10, 1000, 1048576));
        assertEquals("INVALID_RULE", thrown.getErrorCode());
    }

    @Test
    void testInputSizeBoundary() {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("small", "abc");

        List<MaskingRuleConfig> rules = List.of();

        MaskJsonResult result = assertDoesNotThrow(() -> 
                service.maskJson(input, rules, List.of(), 10, 1000, 100));
        assertEquals(0, result.maskedFieldCount());
    }

    @Test
    void testAllowConflictFlag() {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("field", "value");

        List<MaskingRuleConfig> rules = List.of(
                MaskingRuleConfig.builder()
                        .keyName("field")
                        .strategy(MaskingStrategy.KEEP_PREFIX_SUFFIX)
                        .allowConflict(true)
                        .build(),
                MaskingRuleConfig.builder()
                        .keyName("field")
                        .strategy(MaskingStrategy.FULL_MASK)
                        .build()
        );

        MaskJsonResult result = assertDoesNotThrow(() -> 
                service.maskJson(input, rules, List.of(), 10, 1000, 1048576));
        assertEquals(1, result.maskedFieldCount());
    }

    @Test
    void testUnicodeCodePointHandling() {
        String emojiText = "😀emoji😀test😀";
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("emoji", emojiText);

        List<MaskingRuleConfig> rules = List.of(
                MaskingRuleConfig.builder()
                        .keyName("emoji")
                        .strategy(MaskingStrategy.KEEP_PREFIX_SUFFIX)
                        .prefixLength(1)
                        .suffixLength(1)
                        .build()
        );

        MaskJsonResult result = service.maskJson(input, rules, List.of(), 10, 1000, 1048576);
        String masked = result.maskedJsonString();
        assertEquals(1, result.maskedFieldCount());
    }

    @Test
    void testEmptyRulesPassThrough() {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("field1", "value1");
        input.put("field2", 123);

        List<MaskingRuleConfig> rules = List.of();

        MaskJsonResult result = service.maskJson(input, rules, List.of(), 10, 1000, 1048576);
        assertEquals(0, result.maskedFieldCount());
    }

    @Test
    void testWhitelistByFullPath() {
        Map<String, Object> input = new LinkedHashMap<>();
        Map<String, Object> inner = new LinkedHashMap<>();
        inner.put("phone", "13900139000");
        input.put("user", inner);
        input.put("phone", "13800138000");

        List<MaskingRuleConfig> rules = List.of(
                MaskingRuleConfig.builder()
                        .keyName("phone")
                        .strategy(MaskingStrategy.FULL_MASK)
                        .build()
        );

        List<String> whitelist = List.of("user.phone");

        MaskJsonResult result = service.maskJson(input, rules, whitelist, 10, 1000, 1048576);
        assertTrue(result.maskedJsonString().contains("\"phone\":\"13900139000\""));
        assertEquals(1, result.maskedFieldCount());
    }
}
