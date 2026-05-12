package com.devtools.restmock.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.devtools.restmock.MockRule;
import com.devtools.restmock.RestMockService;
import com.devtools.restmock.RestMockValidateRequest;
import com.devtools.restmock.RestMockValidateResult;
import com.devtools.restmock.RuleSummary;

class RestMockServiceSuccessTest {

    private final RestMockService service = new RestMockService();

    @Test
    void testValidRulesNoConflicts() {
        List<MockRule> rules = List.of(
                new MockRule(
                        "/api/users",
                        "GET",
                        200,
                        Map.of("Content-Type", "application/json"),
                        "{\"users\": []}",
                        "application/json",
                        "json",
                        10
                ),
                new MockRule(
                        "/api/users/{id}",
                        "GET",
                        200,
                        Map.of("Content-Type", "application/json"),
                        "{\"id\": \"{{userId}}\", \"name\": \"Test\"}",
                        "application/json",
                        "json",
                        5
                ),
                new MockRule(
                        "/api/orders",
                        "POST",
                        201,
                        Map.of("Location", "/api/orders/1"),
                        "{\"id\": 1}",
                        "application/json",
                        "json",
                        0
                )
        );

        RestMockValidateRequest request = new RestMockValidateRequest(rules, null, null, true);
        RestMockValidateResult result = service.validate(request);

        assertNotNull(result);
        assertEquals(3, result.totalRules());
        assertEquals(3, result.validRules());
        assertEquals(0, result.invalidRules());
        assertEquals(0, result.conflictGroups());
        assertTrue(result.errors().isEmpty());

        assertEquals(3, result.summaries().size());

        RuleSummary s1 = result.summaries().get(0);
        assertEquals("/api/users", s1.path());
        assertEquals("GET", s1.method());
        assertEquals(200, s1.statusCode());
        assertEquals(10, s1.priority());
        assertEquals("STATIC", s1.pathType());

        RuleSummary s2 = result.summaries().get(1);
        assertEquals("/api/users/{id}", s2.path());
        assertTrue(s2.hasTemplatePlaceholders());
        assertEquals(1, s2.placeholders().size());
        assertEquals("userId", s2.placeholders().get(0));
        assertEquals("PATH_PARAMETER", s2.pathType());

        RuleSummary s3 = result.summaries().get(2);
        assertEquals("POST", s3.method());
        assertEquals(201, s3.statusCode());
    }

    @Test
    void testWildcardPathsDifferentPriorityNoConflict() {
        List<MockRule> rules = List.of(
                new MockRule(
                        "/api/**",
                        "GET",
                        404,
                        Map.of(),
                        "{\"error\": \"not found\"}",
                        "application/json",
                        "json",
                        1
                ),
                new MockRule(
                        "/api/users",
                        "GET",
                        200,
                        Map.of(),
                        "[]",
                        "application/json",
                        "json",
                        10
                ),
                new MockRule(
                        "/api/users/*",
                        "GET",
                        200,
                        Map.of(),
                        "{}",
                        "application/json",
                        "json",
                        5
                )
        );

        RestMockValidateRequest request = new RestMockValidateRequest(rules, null, null, true);
        RestMockValidateResult result = service.validate(request);

        assertNotNull(result);
        assertEquals(3, result.totalRules());
        assertEquals(3, result.validRules());
        assertEquals(0, result.conflictGroups());

        RuleSummary s0 = result.summaries().get(0);
        assertEquals("MULTI_SEGMENT_WILDCARD", s0.pathType());

        RuleSummary s2 = result.summaries().get(2);
        assertEquals("SINGLE_SEGMENT_WILDCARD", s2.pathType());
    }

    @Test
    void testEmptyRulesList() {
        List<MockRule> rules = List.of();
        RestMockValidateRequest request = new RestMockValidateRequest(rules, null, null, true);
        RestMockValidateResult result = service.validate(request);

        assertNotNull(result);
        assertEquals(0, result.totalRules());
        assertEquals(0, result.validRules());
        assertEquals(0, result.invalidRules());
        assertEquals(0, result.conflictGroups());
        assertTrue(result.summaries().isEmpty());
        assertTrue(result.conflicts().isEmpty());
        assertTrue(result.errors().isEmpty());
    }

    @Test
    void testDeterministicOutputSameRules() {
        List<MockRule> rules = List.of(
                new MockRule("/api/test", "GET", 200, Map.of(), "{}", "application/json", "json", 0),
                new MockRule("/api/test2", "POST", 201, Map.of(), "{\"id\": 1}", "application/json", "json", 5)
        );

        RestMockValidateRequest request1 = new RestMockValidateRequest(rules, null, null, true);
        RestMockValidateResult result1 = service.validate(request1);

        RestMockValidateRequest request2 = new RestMockValidateRequest(rules, null, null, true);
        RestMockValidateResult result2 = service.validate(request2);

        assertEquals(result1.normalizedHash(), result2.normalizedHash());
        assertEquals(result1.totalRules(), result2.totalRules());
        assertEquals(result1.conflictGroups(), result2.conflictGroups());
    }

    @Test
    void testAllMethodsSupported() {
        List<MockRule> rules = List.of(
                new MockRule("/api/a", "GET", 200, Map.of(), "{}", null, null, 0),
                new MockRule("/api/b", "POST", 201, Map.of(), "{}", null, null, 0),
                new MockRule("/api/c", "PUT", 200, Map.of(), "{}", null, null, 0),
                new MockRule("/api/d", "DELETE", 204, Map.of(), null, null, null, 0),
                new MockRule("/api/e", "PATCH", 200, Map.of(), "{}", null, null, 0),
                new MockRule("/api/f", "HEAD", 200, Map.of(), null, null, null, 0),
                new MockRule("/api/g", "OPTIONS", 200, Map.of(), null, null, null, 0),
                new MockRule("/api/h", "TRACE", 200, Map.of(), null, null, null, 0)
        );

        RestMockValidateRequest request = new RestMockValidateRequest(rules, null, null, true);
        RestMockValidateResult result = service.validate(request);

        assertEquals(8, result.totalRules());
        assertEquals(8, result.validRules());
        assertEquals(0, result.errors().size());
    }

    @Test
    void testValidStatusCodeRanges() {
        List<MockRule> rules = List.of(
                new MockRule("/api/100", "GET", 100, Map.of(), "{}", null, null, 0),
                new MockRule("/api/200", "GET", 200, Map.of(), "{}", null, null, 0),
                new MockRule("/api/301", "GET", 301, Map.of(), "{}", null, null, 0),
                new MockRule("/api/404", "GET", 404, Map.of(), "{}", null, null, 0),
                new MockRule("/api/500", "GET", 500, Map.of(), "{}", null, null, 0)
        );

        RestMockValidateRequest request = new RestMockValidateRequest(rules, null, null, true);
        RestMockValidateResult result = service.validate(request);

        assertEquals(5, result.totalRules());
        assertEquals(5, result.validRules());
        assertEquals(0, result.errors().size());
    }

    @Test
    void testNullStatusCodeUsesDefault() {
        MockRule rule = new MockRule(
                "/api/test",
                "GET",
                null,
                Map.of(),
                "{}",
                null,
                null,
                null
        );

        RestMockValidateRequest request = new RestMockValidateRequest(List.of(rule), null, null, true);
        RestMockValidateResult result = service.validate(request);

        assertEquals(1, result.totalRules());
        assertEquals(1, result.validRules());

        RuleSummary summary = result.summaries().get(0);
        assertEquals(200, summary.statusCode());
        assertEquals(0, summary.priority());
        assertEquals("application/json", summary.contentType());
    }
}
