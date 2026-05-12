package com.devtools.featflag.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.featflag.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

class FeatFlagServiceCoreTest {

    private FeatFlagService service;
    private static final String NAMESPACE = "test";
    private static final String VERSION = "v1";

    @BeforeEach
    void setUp() {
        service = new FeatFlagService();
    }

    @Test
    void testEvaluateBooleanFlagFullRollout() {
        Map<String, FlagConfig> flags = new HashMap<>();
        flags.put("feature_A", new FlagConfig(
                "feature_A", NAMESPACE, VERSION, FlagConfig.FlagType.BOOLEAN,
                true, 100, null, null, null
        ));
        service.loadLocalSnapshot(new FlagSnapshot(NAMESPACE, VERSION, flags));

        List<EvalItem> items = List.of(new EvalItem("feature_A", "user123", NAMESPACE, VERSION, null));
        EvalResult result = service.evaluate(items, false);

        assertTrue(result.allSuccess());
        assertEquals(1, result.successCount());
        assertEquals(0, result.errorCount());

        EvalResultItem item = result.items().get(0);
        assertTrue(item.enabled());
        assertEquals("LOCAL", item.source());
        assertNull(item.errorCode());
    }

    @Test
    void testEvaluateBooleanFlagZeroRollout() {
        Map<String, FlagConfig> flags = new HashMap<>();
        flags.put("feature_B", new FlagConfig(
                "feature_B", NAMESPACE, VERSION, FlagConfig.FlagType.BOOLEAN,
                false, 0, null, null, null
        ));
        service.loadLocalSnapshot(new FlagSnapshot(NAMESPACE, VERSION, flags));

        List<EvalItem> items = List.of(new EvalItem("feature_B", "user456", NAMESPACE, VERSION, null));
        EvalResult result = service.evaluate(items, false);

        assertTrue(result.allSuccess());
        assertFalse(result.items().get(0).enabled());
    }

    @Test
    void testEvaluateBooleanFlagWithPercentage() {
        Map<String, FlagConfig> flags = new HashMap<>();
        flags.put("feature_C", new FlagConfig(
                "feature_C", NAMESPACE, VERSION, FlagConfig.FlagType.BOOLEAN,
                false, 50, null, null, "salt1"
        ));
        service.loadLocalSnapshot(new FlagSnapshot(NAMESPACE, VERSION, flags));

        List<EvalItem> items = List.of(
                new EvalItem("feature_C", "user_low", NAMESPACE, VERSION, null),
                new EvalItem("feature_C", "user_high", NAMESPACE, VERSION, null)
        );
        EvalResult result = service.evaluate(items, false);

        assertTrue(result.allSuccess());
        assertEquals(2, result.items().size());
    }

    @Test
    void testEvaluateVariantFlag() {
        Map<String, Integer> weights = new HashMap<>();
        weights.put("red", 50);
        weights.put("blue", 50);

        Map<String, Object> payloads = new HashMap<>();
        payloads.put("red", Map.of("color", "#FF0000"));
        payloads.put("blue", Map.of("color", "#0000FF"));

        Map<String, FlagConfig> flags = new HashMap<>();
        flags.put("button_color", new FlagConfig(
                "button_color", NAMESPACE, VERSION, FlagConfig.FlagType.VARIANT,
                false, 100, weights, payloads, "variant_salt"
        ));
        service.loadLocalSnapshot(new FlagSnapshot(NAMESPACE, VERSION, flags));

        List<EvalItem> items = List.of(
                new EvalItem("button_color", "user1", NAMESPACE, VERSION, null)
        );
        EvalResult result = service.evaluate(items, false);

        assertTrue(result.allSuccess());
        EvalResultItem item = result.items().get(0);
        assertTrue(item.enabled());
        assertNotNull(item.variantKey());
        assertTrue(item.variantKey().equals("red") || item.variantKey().equals("blue"));
    }

    @Test
    void testUnknownFlagKeyReturnsError() {
        Map<String, FlagConfig> flags = new HashMap<>();
        service.loadLocalSnapshot(new FlagSnapshot(NAMESPACE, VERSION, flags));

        List<EvalItem> items = List.of(new EvalItem("unknown_key", "user1", NAMESPACE, VERSION, null));
        EvalResult result = service.evaluate(items, false);

        assertFalse(result.allSuccess());
        assertEquals(1, result.errorCount());
        EvalResultItem item = result.items().get(0);
        assertEquals("UNKNOWN_KEY", item.errorCode());
    }

    @Test
    void testInvalidPercentageInConfigThrows() {
        Map<String, FlagConfig> flags = new HashMap<>();
        flags.put("bad_flag", new FlagConfig(
                "bad_flag", NAMESPACE, VERSION, FlagConfig.FlagType.BOOLEAN,
                true, 150, null, null, null
        ));
        service.loadLocalSnapshot(new FlagSnapshot(NAMESPACE, VERSION, flags));

        List<EvalItem> items = List.of(new EvalItem("bad_flag", "user1", NAMESPACE, VERSION, null));

        assertThrows(FeatFlagException.class, () -> service.evaluate(items, false));
    }

    @Test
    void testKeyTooLongReturnsError() {
        String longKey = "a".repeat(300);
        Map<String, FlagConfig> flags = new HashMap<>();
        service.loadLocalSnapshot(new FlagSnapshot(NAMESPACE, VERSION, flags));

        List<EvalItem> items = List.of(new EvalItem("key", longKey, NAMESPACE, VERSION, null));
        EvalResult result = service.evaluate(items, false);

        assertEquals(1, result.errorCount());
        assertEquals("KEY_TOO_LONG", result.items().get(0).errorCode());
    }

    @Test
    void testBatchSizeExceededThrows() {
        Map<String, FlagConfig> flags = new HashMap<>();
        service.loadLocalSnapshot(new FlagSnapshot(NAMESPACE, VERSION, flags));

        List<EvalItem> items = new java.util.ArrayList<>();
        for (int i = 0; i <= FeatFlagService.getMaxBatchSize(); i++) {
            items.add(new EvalItem("key" + i, "user", NAMESPACE, VERSION, null));
        }

        assertThrows(FeatFlagException.class, () -> service.evaluate(items, false));
    }
}
