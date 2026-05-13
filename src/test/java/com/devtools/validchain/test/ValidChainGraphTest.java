package com.devtools.validchain.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.validchain.GraphValidationResult;
import com.devtools.validchain.RuleDefinition;
import com.devtools.validchain.RuleGraphValidator;
import com.devtools.validchain.RuleSnapshot;
import com.devtools.validchain.RuleType;
import com.devtools.validchain.ValidChainException;
import com.devtools.validchain.ValidChainService;

class ValidChainGraphTest {

    private ValidChainService service;
    private RuleGraphValidator validator;

    @BeforeEach
    void setUp() {
        service = new ValidChainService();
        validator = new RuleGraphValidator();
    }

    @Test
    void testValidGraph() {
        List<RuleDefinition> rules = new ArrayList<>();
        rules.add(new RuleDefinition("username_rule", RuleType.FIELD, "username",
                List.of(), "FIELD_NOT_BLANK", "validchain.not_blank", Map.of(), 1, false));
        rules.add(new RuleDefinition("password_rule", RuleType.FIELD, "password",
                List.of(), "FIELD_NOT_BLANK", "validchain.not_blank", Map.of(), 1, false));
        rules.add(new RuleDefinition("confirm_password_rule", RuleType.CROSS_FIELD, "password",
                List.of("password"), "CROSS_PASSWORD_MATCH", "validchain.password_match", Map.of(), 10, false));

        GraphValidationResult result = validator.validate(rules);

        assertTrue(result.valid());
        assertTrue(result.cycleRules().isEmpty());
        assertTrue(result.unreachableRules().isEmpty());
    }

    @Test
    void testCycleDetection() {
        List<RuleDefinition> rules = new ArrayList<>();
        rules.add(new RuleDefinition("rule_a", RuleType.FIELD, "field_a",
                List.of("field_b"), "FIELD_NOT_NULL", "validchain.not_null", Map.of(), 1, false));
        rules.add(new RuleDefinition("rule_b", RuleType.FIELD, "field_b",
                List.of("field_a"), "FIELD_NOT_NULL", "validchain.not_null", Map.of(), 1, false));

        GraphValidationResult result = validator.validate(rules);

        assertFalse(result.valid());
        assertFalse(result.cycleRules().isEmpty());
        assertTrue(result.errorMessage().contains("cycle"));
    }

    @Test
    void testCrossFieldRuleWithValidDependencies() {
        List<RuleDefinition> rules = new ArrayList<>();
        rules.add(new RuleDefinition("password_rule", RuleType.FIELD, "password",
                List.of(), "FIELD_NOT_BLANK", "validchain.not_blank", Map.of(), 1, false));
        rules.add(new RuleDefinition("confirm_password_rule", RuleType.CROSS_FIELD, "password",
                List.of("password"), "CROSS_PASSWORD_MATCH", "validchain.password_match", Map.of(), 10, false));

        GraphValidationResult result = validator.validate(rules);

        assertTrue(result.valid());
        assertTrue(result.cycleRules().isEmpty());
        assertTrue(result.unreachableRules().isEmpty());
    }

    @Test
    void testMultiFieldGraph() {
        List<RuleDefinition> rules = new ArrayList<>();
        rules.add(new RuleDefinition("first_name", RuleType.FIELD, "firstName",
                List.of(), "FIELD_NOT_BLANK", "validchain.not_blank", Map.of(), 1, false));
        rules.add(new RuleDefinition("last_name", RuleType.FIELD, "lastName",
                List.of(), "FIELD_NOT_BLANK", "validchain.not_blank", Map.of(), 1, false));
        rules.add(new RuleDefinition("email_rule", RuleType.FIELD, "email",
                List.of(), "FIELD_EMAIL", "validchain.email_format", Map.of(), 2, false));
        rules.add(new RuleDefinition("start_end", RuleType.CROSS_FIELD, "startDate",
                List.of("endDate"), "CROSS_START_BEFORE_END", "validchain.start_before_end",
                Map.of("startField", "startDate", "endField", "endDate"), 10, false));

        GraphValidationResult result = validator.validate(rules);

        assertTrue(result.valid());
        assertTrue(result.cycleRules().isEmpty());
        assertTrue(result.unreachableRules().isEmpty());
    }

    @Test
    void testLoadSnapshotWithInvalidGraphThrows() {
        List<RuleDefinition> rules = new ArrayList<>();
        rules.add(new RuleDefinition("rule_a", RuleType.FIELD, "field_a",
                List.of("field_b"), "FIELD_NOT_NULL", "validchain.not_null", Map.of(), 1, false));
        rules.add(new RuleDefinition("rule_b", RuleType.FIELD, "field_b",
                List.of("field_a"), "FIELD_NOT_NULL", "validchain.not_null", Map.of(), 1, false));

        ValidChainException exception = assertThrows(ValidChainException.class, () ->
                service.loadSnapshot(new RuleSnapshot("test_snapshot", "v1", rules)));

        assertEquals("GRAPH_INVALID", exception.getErrorCode());
    }

    @Test
    void testEmptyRules() {
        GraphValidationResult result = validator.validate(List.of());

        assertTrue(result.valid());
    }

    @Test
    void testNullRules() {
        GraphValidationResult result = validator.validate(null);

        assertTrue(result.valid());
    }

    @Test
    void testSingleRuleNoDependencies() {
        List<RuleDefinition> rules = List.of(
                new RuleDefinition("single_rule", RuleType.FIELD, "field",
                        List.of(), "FIELD_NOT_NULL", "validchain.not_null", Map.of(), 1, false)
        );

        GraphValidationResult result = validator.validate(rules);

        assertTrue(result.valid());
    }
}
