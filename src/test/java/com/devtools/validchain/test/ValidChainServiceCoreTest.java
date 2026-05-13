package com.devtools.validchain.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.validchain.RuleDefinition;
import com.devtools.validchain.RuleSnapshot;
import com.devtools.validchain.RuleType;
import com.devtools.validchain.ValidChainException;
import com.devtools.validchain.ValidChainService;
import com.devtools.validchain.ValidationResult;
import com.devtools.validchain.Violation;

class ValidChainServiceCoreTest {

    private ValidChainService service;
    private static final String SNAPSHOT_ID = "user_registration";
    private static final String VERSION = "v1";

    @BeforeEach
    void setUp() {
        service = new ValidChainService();
    }

    @Test
    void testMultiFieldValidationSuccess() {
        List<RuleDefinition> rules = new ArrayList<>();
        rules.add(new RuleDefinition("username_not_blank", RuleType.FIELD, "username",
                List.of(), "FIELD_NOT_BLANK", "validchain.not_blank", Map.of(), 1, false));
        rules.add(new RuleDefinition("username_min_length", RuleType.FIELD, "username",
                List.of(), "FIELD_MIN_LENGTH", "validchain.min_length", Map.of("min", "3"), 2, false));
        rules.add(new RuleDefinition("email_not_null", RuleType.FIELD, "email",
                List.of(), "FIELD_NOT_NULL", "validchain.not_null", Map.of(), 1, false));
        rules.add(new RuleDefinition("email_format", RuleType.FIELD, "email",
                List.of(), "FIELD_EMAIL", "validchain.email_format", Map.of(), 2, false));

        service.loadSnapshot(new RuleSnapshot(SNAPSHOT_ID, VERSION, rules));

        Map<String, Object> fieldValues = new HashMap<>();
        fieldValues.put("username", "john_doe");
        fieldValues.put("email", "john@example.com");

        ValidationResult result = service.validate(SNAPSHOT_ID, VERSION, fieldValues, "zh-CN");

        assertTrue(result.valid());
        assertEquals(4, result.totalRulesEvaluated());
        assertTrue(result.violations().isEmpty());
    }

    @Test
    void testShortCircuitOnFieldLevel() {
        List<RuleDefinition> rules = new ArrayList<>();
        rules.add(new RuleDefinition("username_not_blank", RuleType.FIELD, "username",
                List.of(), "FIELD_NOT_BLANK", "validchain.not_blank", Map.of(), 1, true));
        rules.add(new RuleDefinition("username_min_length", RuleType.FIELD, "username",
                List.of(), "FIELD_MIN_LENGTH", "validchain.min_length", Map.of("min", "3"), 2, false));
        rules.add(new RuleDefinition("username_max_length", RuleType.FIELD, "username",
                List.of(), "FIELD_MAX_LENGTH", "validchain.max_length", Map.of("max", "20"), 3, false));
        rules.add(new RuleDefinition("email_format", RuleType.FIELD, "email",
                List.of(), "FIELD_EMAIL", "validchain.email_format", Map.of(), 10, false));

        service.loadSnapshot(new RuleSnapshot(SNAPSHOT_ID, VERSION, rules));

        Map<String, Object> fieldValues = new HashMap<>();
        fieldValues.put("username", "  ");
        fieldValues.put("email", "invalid-email");

        ValidationResult result = service.validate(SNAPSHOT_ID, VERSION, fieldValues, "zh-CN");

        assertFalse(result.valid());
        assertEquals(4, result.totalRulesEvaluated());
        assertTrue(result.shortCircuited() > 0);

        List<Violation> violations = result.violations();
        assertFalse(violations.isEmpty());
        assertEquals("FIELD_NOT_BLANK", violations.get(0).errorCode());

        boolean hasMinLength = violations.stream().anyMatch(v -> "FIELD_MIN_LENGTH".equals(v.errorCode()));
        assertFalse(hasMinLength);
    }

    @Test
    void testCycleDetectionThrowsException() {
        List<RuleDefinition> rules = new ArrayList<>();
        rules.add(new RuleDefinition("rule_a", RuleType.FIELD, "field_a",
                List.of("field_b"), "FIELD_NOT_NULL", "validchain.not_null", Map.of(), 1, false));
        rules.add(new RuleDefinition("rule_b", RuleType.FIELD, "field_b",
                List.of("field_a"), "FIELD_NOT_NULL", "validchain.not_null", Map.of(), 1, false));

        ValidChainException exception = assertThrows(ValidChainException.class, () ->
                service.loadSnapshot(new RuleSnapshot(SNAPSHOT_ID, VERSION, rules)));

        assertEquals("GRAPH_INVALID", exception.getErrorCode());
        assertTrue(exception.getMessage().contains("cycle"));
    }

    @Test
    void testBatchSizeExceededThrowsException() {
        List<RuleDefinition> rules = new ArrayList<>();
        rules.add(new RuleDefinition("username_not_null", RuleType.FIELD, "username",
                List.of(), "FIELD_NOT_NULL", "validchain.not_null", Map.of(), 1, false));
        service.loadSnapshot(new RuleSnapshot(SNAPSHOT_ID, VERSION, rules));

        List<Map<String, Object>> batch = new ArrayList<>();
        for (int i = 0; i <= ValidChainService.getMaxBatchSize(); i++) {
            batch.add(Map.of("username", "user" + i));
        }

        ValidChainException exception = assertThrows(ValidChainException.class, () ->
                service.validateBatch(SNAPSHOT_ID, VERSION, batch, "zh-CN"));

        assertEquals("BATCH_SIZE_EXCEEDED", exception.getErrorCode());
    }

    @Test
    void testCrossFieldValidation() {
        List<RuleDefinition> rules = new ArrayList<>();
        rules.add(new RuleDefinition("password_not_blank", RuleType.FIELD, "password",
                List.of(), "FIELD_NOT_BLANK", "validchain.not_blank", Map.of(), 1, false));
        rules.add(new RuleDefinition("password_match", RuleType.CROSS_FIELD, "password",
                List.of("confirmPassword"), "CROSS_PASSWORD_MATCH", "validchain.password_match", Map.of(), 10, false));

        service.loadSnapshot(new RuleSnapshot(SNAPSHOT_ID, VERSION, rules));

        Map<String, Object> fieldValues = new HashMap<>();
        fieldValues.put("password", "secret123");
        fieldValues.put("confirmPassword", "different");

        ValidationResult result = service.validate(SNAPSHOT_ID, VERSION, fieldValues, "zh-CN");

        assertFalse(result.valid());
        assertEquals(2, result.totalRulesEvaluated());

        List<Violation> violations = result.violations();
        assertTrue(violations.stream().anyMatch(v -> "CROSS_PASSWORD_MATCH".equals(v.errorCode())));
    }

    @Test
    void testDedupByErrorCodePerField() {
        List<RuleDefinition> rules = new ArrayList<>();
        rules.add(new RuleDefinition("not_null_1", RuleType.FIELD, "username",
                List.of(), "FIELD_NOT_NULL", "validchain.not_null", Map.of(), 1, false));
        rules.add(new RuleDefinition("not_null_2", RuleType.FIELD, "username",
                List.of(), "FIELD_NOT_NULL", "validchain.not_null", Map.of(), 2, false));

        service.loadSnapshot(new RuleSnapshot(SNAPSHOT_ID, VERSION, rules));

        Map<String, Object> fieldValues = new HashMap<>();
        fieldValues.put("username", null);

        ValidationResult result = service.validate(SNAPSHOT_ID, VERSION, fieldValues, "zh-CN");

        assertFalse(result.valid());
        assertEquals(2, result.totalRulesEvaluated());
        assertEquals(1, result.violations().size());
    }

    @Test
    void testInternationalization() {
        List<RuleDefinition> rules = new ArrayList<>();
        rules.add(new RuleDefinition("not_null", RuleType.FIELD, "username",
                List.of(), "FIELD_NOT_NULL", "validchain.not_null", Map.of(), 1, false));

        service.loadSnapshot(new RuleSnapshot(SNAPSHOT_ID, VERSION, rules));

        Map<String, Object> fieldValues = new HashMap<>();
        fieldValues.put("username", null);

        ValidationResult zhResult = service.validate(SNAPSHOT_ID, VERSION, fieldValues, "zh-CN");
        ValidationResult enResult = service.validate(SNAPSHOT_ID, VERSION, fieldValues, "en-US");

        assertEquals("FIELD_NOT_NULL", zhResult.violations().get(0).errorCode());
        assertEquals("FIELD_NOT_NULL", enResult.violations().get(0).errorCode());
        assertNotEquals(zhResult.violations().get(0).message(), enResult.violations().get(0).message());
    }
}
