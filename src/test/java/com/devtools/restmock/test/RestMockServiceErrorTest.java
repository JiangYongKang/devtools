package com.devtools.restmock.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.devtools.restmock.MockRule;
import com.devtools.restmock.RestMockException;
import com.devtools.restmock.RestMockService;
import com.devtools.restmock.RestMockValidateRequest;
import com.devtools.restmock.RestMockValidateResult;
import com.devtools.restmock.RuleConflictInfo;
import com.devtools.restmock.ValidationError;

class RestMockServiceErrorTest {

    private final RestMockService service = new RestMockService();

    @Test
    void testExactPathConflictSamePriority() {
        List<MockRule> rules = List.of(
                new MockRule("/api/users", "GET", 200, Map.of(), "{}", null, null, 0),
                new MockRule("/api/users", "GET", 201, Map.of(), "{\"id\":1}", null, null, 0)
        );

        RestMockValidateRequest request = new RestMockValidateRequest(rules, null, null, true);
        RestMockValidateResult result = service.validate(request);

        assertEquals(2, result.totalRules());
        assertEquals(2, result.validRules());
        assertEquals(1, result.conflictGroups());

        assertEquals(1, result.conflicts().size());
        RuleConflictInfo conflict = result.conflicts().get(0);
        assertEquals("EXACT_PATH", conflict.conflictType());
        assertEquals("/api/users", conflict.pathPattern());
        assertEquals("GET", conflict.method());
        assertEquals(2, conflict.ruleIndices().size());
        assertTrue(conflict.ruleIndices().contains(0));
        assertTrue(conflict.ruleIndices().contains(1));
    }

    @Test
    void testWildcardOverlapConflict() {
        List<MockRule> rules = List.of(
                new MockRule("/api/**", "GET", 404, Map.of(), "{}", null, null, 0),
                new MockRule("/api/users/{id}", "GET", 200, Map.of(), "{}", null, null, 0)
        );

        RestMockValidateRequest request = new RestMockValidateRequest(rules, null, null, true);
        RestMockValidateResult result = service.validate(request);

        assertEquals(1, result.conflictGroups());
        RuleConflictInfo conflict = result.conflicts().get(0);
        assertEquals("WILDCARD_OVERLAP", conflict.conflictType());
    }

    @Test
    void testSingleWildcardOverlapConflict() {
        List<MockRule> rules = List.of(
                new MockRule("/api/*", "GET", 404, Map.of(), "{}", null, null, 0),
                new MockRule("/api/users", "GET", 200, Map.of(), "{}", null, null, 0)
        );

        RestMockValidateRequest request = new RestMockValidateRequest(rules, null, null, true);
        RestMockValidateResult result = service.validate(request);

        assertEquals(1, result.conflictGroups());
        RuleConflictInfo conflict = result.conflicts().get(0);
        assertEquals("SINGLE_WILDCARD_OVERLAP", conflict.conflictType());
    }

    @Test
    void testDifferentPriorityNoConflict() {
        List<MockRule> rules = List.of(
                new MockRule("/api/**", "GET", 404, Map.of(), "{}", null, null, 1),
                new MockRule("/api/users", "GET", 200, Map.of(), "{}", null, null, 10)
        );

        RestMockValidateRequest request = new RestMockValidateRequest(rules, null, null, true);
        RestMockValidateResult result = service.validate(request);

        assertEquals(0, result.conflictGroups());
        assertTrue(result.conflicts().isEmpty());
    }

    @Test
    void testInvalidMethod() {
        MockRule rule = new MockRule(
                "/api/test",
                "INVALID",
                200,
                Map.of(),
                "{}",
                null,
                null,
                0
        );

        RestMockValidateRequest request = new RestMockValidateRequest(List.of(rule), null, null, true);
        RestMockValidateResult result = service.validate(request);

        assertEquals(1, result.totalRules());
        assertEquals(0, result.validRules());
        assertEquals(1, result.invalidRules());
        assertFalse(result.errors().isEmpty());

        ValidationError error = result.errors().get(0);
        assertEquals("INVALID_METHOD", error.errorCode());
        assertEquals(0, error.ruleIndex());
        assertEquals("method", error.field());
    }

    @Test
    void testNullPath() {
        MockRule rule = new MockRule(
                null,
                "GET",
                200,
                Map.of(),
                "{}",
                null,
                null,
                0
        );

        RestMockValidateRequest request = new RestMockValidateRequest(List.of(rule), null, null, true);
        RestMockValidateResult result = service.validate(request);

        assertEquals(0, result.validRules());
        assertFalse(result.errors().isEmpty());
        assertEquals("INVALID_PATH", result.errors().get(0).errorCode());
    }

    @Test
    void testPathWithoutLeadingSlash() {
        MockRule rule = new MockRule(
                "api/test",
                "GET",
                200,
                Map.of(),
                "{}",
                null,
                null,
                0
        );

        RestMockValidateRequest request = new RestMockValidateRequest(List.of(rule), null, null, true);
        RestMockValidateResult result = service.validate(request);

        assertEquals(0, result.validRules());
        ValidationError error = result.errors().get(0);
        assertEquals("INVALID_PATH", error.errorCode());
        assertEquals("path", error.field());
    }

    @Test
    void testInvalidJsonBody() {
        MockRule rule = new MockRule(
                "/api/test",
                "GET",
                200,
                Map.of(),
                "{invalid json",
                "application/json",
                "json",
                0
        );

        RestMockValidateRequest request = new RestMockValidateRequest(List.of(rule), null, null, true);
        RestMockValidateResult result = service.validate(request);

        assertEquals(0, result.validRules());
        ValidationError error = result.errors().get(0);
        assertEquals("INVALID_BODY_TEMPLATE", error.errorCode());
        assertEquals("body", error.field());
        assertNotNull(error.snippet());
    }

    @Test
    void testInvalidStatusCode() {
        MockRule rule = new MockRule(
                "/api/test",
                "GET",
                999,
                Map.of(),
                "{}",
                null,
                null,
                0
        );

        RestMockValidateRequest request = new RestMockValidateRequest(List.of(rule), null, null, true);
        RestMockValidateResult result = service.validate(request);

        assertEquals(0, result.validRules());
        ValidationError error = result.errors().get(0);
        assertEquals("INVALID_STATUS_CODE", error.errorCode());
        assertEquals("statusCode", error.field());
    }

    @Test
    void testDisallowedHeader() {
        MockRule rule = new MockRule(
                "/api/test",
                "GET",
                200,
                Map.of("Connection", "keep-alive"),
                "{}",
                null,
                null,
                0
        );

        RestMockValidateRequest request = new RestMockValidateRequest(List.of(rule), null, null, true);
        RestMockValidateResult result = service.validate(request);

        assertEquals(0, result.validRules());
        ValidationError error = result.errors().get(0);
        assertEquals("INVALID_HEADER", error.errorCode());
        assertEquals("headers", error.field());
    }

    @Test
    void testNullRequestThrowsException() {
        RestMockException exception = assertThrows(RestMockException.class, () -> service.validate(null));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testTooManyRulesThrowsException() {
        List<MockRule> rules = new ArrayList<>();
        for (int i = 0; i < 101; i++) {
            rules.add(new MockRule("/api/" + i, "GET", 200, Map.of(), "{}", null, null, 0));
        }

        RestMockValidateRequest request = new RestMockValidateRequest(rules, null, null, true);

        RestMockException exception = assertThrows(RestMockException.class, () -> service.validate(request));
        assertEquals("TOO_MANY_RULES", exception.getErrorCode());
    }

    @Test
    void testCustomMaxRuleCount() {
        List<MockRule> rules = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            rules.add(new MockRule("/api/" + i, "GET", 200, Map.of(), "{}", null, null, 0));
        }

        RestMockValidateRequest request = new RestMockValidateRequest(rules, 5, null, true);

        RestMockException exception = assertThrows(RestMockException.class, () -> service.validate(request));
        assertEquals("TOO_MANY_RULES", exception.getErrorCode());
    }

    @Test
    void testDisableConflictDetection() {
        List<MockRule> rules = List.of(
                new MockRule("/api/users", "GET", 200, Map.of(), "{}", null, null, 0),
                new MockRule("/api/users", "GET", 201, Map.of(), "{\"id\":1}", null, null, 0)
        );

        RestMockValidateRequest request = new RestMockValidateRequest(rules, null, null, false);
        RestMockValidateResult result = service.validate(request);

        assertEquals(2, result.totalRules());
        assertEquals(2, result.validRules());
        assertEquals(0, result.conflictGroups());
        assertTrue(result.conflicts().isEmpty());
    }

    @Test
    void testMethodLowercaseNormalized() {
        MockRule rule = new MockRule(
                "/api/test",
                "get",
                200,
                Map.of(),
                "{}",
                null,
                null,
                0
        );

        RestMockValidateRequest request = new RestMockValidateRequest(List.of(rule), null, null, true);
        RestMockValidateResult result = service.validate(request);

        assertEquals(1, result.validRules());
        assertEquals("GET", result.summaries().get(0).method());
    }
}
