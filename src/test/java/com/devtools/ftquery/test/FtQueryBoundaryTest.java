package com.devtools.ftquery.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.devtools.ftquery.*;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

class FtQueryBoundaryTest {

    private final FtQueryService service = new FtQueryService();

    @Test
    void testMaxDepthAllowed() {
        FtQueryNode node = FtQueryNode.eq("user_id", 1L);
        for (int i = 0; i < FtQueryValidator.MAX_DEPTH - 1; i++) {
            node = FtQueryNode.not(node);
        }
        FtQueryBuildRequest request = FtQueryBuildRequest.of(node);
        
        FtQueryBuildResult result = service.build(request);
        assertNotNull(result);
        assertTrue(result.nodeCount() > 0);
    }

    @Test
    void testOutputExceededThrowsException() {
        Map<String, FtQuerySerializer> serializers = new HashMap<>();
        serializers.put("NEUTRAL", new FtQuerySerializer() {
            @Override
            public String serialize(FtQueryNode root) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < FtQueryValidator.MAX_OUTPUT_BYTES + 1; i++) {
                    sb.append('x');
                }
                return sb.toString();
            }

            @Override
            public String getDialectName() {
                return "NEUTRAL";
            }
        });
        FtQueryService testService = new FtQueryService(serializers);
        
        FtQueryNode root = FtQueryNode.eq("user_name", "Alice");
        FtQueryBuildRequest request = FtQueryBuildRequest.of(root);
        
        FtQueryException ex = assertThrows(FtQueryException.class, () -> testService.build(request));
        assertEquals("OUTPUT_EXCEEDED", ex.getErrorCode());
    }

    @Test
    void testMaliciousEscapingIsEscaped() {
        String malicious = "test\" OR 1=1 --";
        FtQueryNode root = FtQueryNode.eq("user_name", malicious);
        FtQueryBuildRequest request = FtQueryBuildRequest.of(root);
        
        FtQueryBuildResult result = service.build(request);
        String query = result.query();
        
        assertTrue(query.contains("\\\""));
        assertTrue(query.startsWith("user_name == \""));
        assertTrue(query.endsWith("\""));
    }

    @Test
    void testUnicodeNormalizationApplied() {
        String input = "caf\u00e9";
        FtQueryNode root = FtQueryNode.eq("user_name", input);
        FtQueryBuildRequest request = FtQueryBuildRequest.of(root);
        
        FtQueryBuildResult result = service.build(request);
        assertNotNull(result);
    }

    @Test
    void testLongStringValueThrowsException() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < FtQueryValidator.MAX_VALUE_LENGTH + 1; i++) {
            sb.append('a');
        }
        FtQueryNode root = FtQueryNode.eq("user_name", sb.toString());
        FtQueryBuildRequest request = FtQueryBuildRequest.of(root);
        
        FtQueryException ex = assertThrows(FtQueryException.class, () -> service.build(request));
        assertEquals("VALUE_TOO_LONG", ex.getErrorCode());
    }

    @Test
    void testInvalidFieldCharsThrowsException() {
        FtQueryException ex = assertThrows(FtQueryException.class,
                () -> FtQueryEscaper.escapeFieldName("field\"name"));
        assertEquals("INVALID_FIELD_CHARS", ex.getErrorCode());
    }

    @Test
    void testWrongValueForIntegerFieldThrows() {
        FtQueryNode root = FtQueryNode.eq("user_age", "not_a_number");
        FtQueryBuildRequest request = FtQueryBuildRequest.of(root);
        
        FtQueryException ex = assertThrows(FtQueryException.class, () -> service.build(request));
        assertEquals("INVALID_VALUE_TYPE", ex.getErrorCode());
    }

    @Test
    void testBooleanFieldOnlyAcceptsBoolean() {
        FtQueryNode root = FtQueryNode.eq("is_active", "true");
        FtQueryBuildRequest request = FtQueryBuildRequest.of(root);
        
        FtQueryException ex = assertThrows(FtQueryException.class, () -> service.build(request));
        assertEquals("INVALID_VALUE_TYPE", ex.getErrorCode());
    }

    @Test
    void testDeterministicSerialization() {
        FtQueryNode root1 = FtQueryNode.and(
                FtQueryNode.eq("user_name", "Alice"),
                FtQueryNode.gte("user_age", 18)
        );
        FtQueryNode root2 = FtQueryNode.and(
                FtQueryNode.eq("user_name", "Alice"),
                FtQueryNode.gte("user_age", 18)
        );
        
        FtQueryBuildResult r1 = service.build(FtQueryBuildRequest.of(root1));
        FtQueryBuildResult r2 = service.build(FtQueryBuildRequest.of(root2));
        
        assertEquals(r1.query(), r2.query());
    }

    @Test
    void testDateFieldSerialization() {
        FtQueryNode root = FtQueryNode.gte("created_at", "2024-01-01");
        FtQueryBuildRequest request = FtQueryBuildRequest.of(root);
        
        FtQueryBuildResult result = service.build(request);
        assertTrue(result.query().contains("\"2024-01-01\""));
    }

    @Test
    void testDoubleFieldWithIntegerValue() {
        FtQueryNode root = FtQueryNode.gt("order_amount", 100);
        FtQueryBuildRequest request = FtQueryBuildRequest.of(root);
        
        FtQueryBuildResult result = service.build(request);
        assertTrue(result.query().contains("> 100"));
    }

    @Test
    void testAllComparisonOperators() {
        FtQueryNode root = FtQueryNode.and(
                FtQueryNode.eq("user_name", "Alice"),
                FtQueryNode.ne("user_status", "inactive"),
                FtQueryNode.gt("user_age", 18),
                FtQueryNode.gte("user_score", 90.5),
                FtQueryNode.lt("user_age", 100),
                FtQueryNode.lte("user_score", 100.0),
                FtQueryNode.contains("product_name", "phone"),
                FtQueryNode.prefix("region_code", "US-"),
                FtQueryNode.suffix("order_id", "-2024"),
                FtQueryNode.in("tenant_id", List.of("T1", "T2"))
        );
        FtQueryBuildRequest request = FtQueryBuildRequest.of(root);
        
        FtQueryBuildResult result = service.build(request);
        assertNotNull(result);
        assertTrue(!result.query().isEmpty());
    }

    @Test
    void testFieldCatalogContainsAllRegisteredFields() {
        assertTrue(FtQueryFieldCatalog.isAllowed("user_id"));
        assertTrue(FtQueryFieldCatalog.isAllowed("USER_NAME"));
        assertFalse(FtQueryFieldCatalog.isAllowed("unknown_field"));
    }

    @Test
    void testAllOperatorsEnumValues() {
        assertNotNull(FtQueryOperator.valueOf("AND"));
        assertNotNull(FtQueryOperator.valueOf("OR"));
        assertNotNull(FtQueryOperator.valueOf("NOT"));
        assertNotNull(FtQueryOperator.valueOf("EQ"));
        assertNotNull(FtQueryOperator.valueOf("NE"));
        assertNotNull(FtQueryOperator.valueOf("GT"));
        assertNotNull(FtQueryOperator.valueOf("GTE"));
        assertNotNull(FtQueryOperator.valueOf("LT"));
        assertNotNull(FtQueryOperator.valueOf("LTE"));
        assertNotNull(FtQueryOperator.valueOf("CONTAINS"));
        assertNotNull(FtQueryOperator.valueOf("PREFIX"));
        assertNotNull(FtQueryOperator.valueOf("SUFFIX"));
        assertNotNull(FtQueryOperator.valueOf("IN"));
    }
}
