package com.devtools.ftquery.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.devtools.ftquery.*;

import java.util.List;

class FtQueryServiceCoreTest {

    private final FtQueryService service = new FtQueryService();

    @Test
    void testBuildSimpleEqSuccess() {
        FtQueryNode root = FtQueryNode.eq("user_name", "Alice");
        FtQueryBuildRequest request = FtQueryBuildRequest.of(root);
        
        FtQueryBuildResult result = service.build(request);
        
        assertEquals("NEUTRAL", result.dialect());
        assertEquals("user_name == \"Alice\"", result.query());
        assertEquals(1, result.nodeCount());
        assertTrue(result.outputBytes() > 0);
    }

    @Test
    void testBuildMultiFieldAndSuccess() {
        FtQueryNode root = FtQueryNode.and(
                FtQueryNode.eq("user_status", "active"),
                FtQueryNode.gte("user_age", 18),
                FtQueryNode.eq("is_active", true)
        );
        FtQueryBuildRequest request = FtQueryBuildRequest.of(root);
        
        FtQueryBuildResult result = service.build(request);
        
        assertTrue(result.query().contains("user_status == \"active\""));
        assertTrue(result.query().contains("user_age >= 18"));
        assertTrue(result.query().contains("is_active == true"));
        assertTrue(result.query().contains(" AND "));
    }

    @Test
    void testBuildOrWithNotSuccess() {
        FtQueryNode root = FtQueryNode.or(
                FtQueryNode.eq("region_code", "US"),
                FtQueryNode.not(FtQueryNode.eq("user_status", "inactive"))
        );
        FtQueryBuildRequest request = FtQueryBuildRequest.of(root);
        
        FtQueryBuildResult result = service.build(request);
        
        assertTrue(result.query().contains(" OR "));
        assertTrue(result.query().contains("NOT ("));
    }

    @Test
    void testBuildContainsWithEscape() {
        FtQueryNode root = FtQueryNode.contains("user_name", "te\"st");
        FtQueryBuildRequest request = FtQueryBuildRequest.of(root);
        
        FtQueryBuildResult result = service.build(request);
        
        assertTrue(result.query().contains("CONTAINS"));
        assertTrue(result.query().contains("\\\""));
    }

    @Test
    void testBuildInOperatorSuccess() {
        FtQueryNode root = FtQueryNode.in("region_code", List.of("US", "EU", "AP"));
        FtQueryBuildRequest request = FtQueryBuildRequest.of(root);
        
        FtQueryBuildResult result = service.build(request);
        
        assertTrue(result.query().contains("region_code IN ["));
        assertTrue(result.query().contains("\"US\""));
        assertTrue(result.query().contains("\"EU\""));
        assertTrue(result.query().contains("\"AP\""));
    }

    @Test
    void testUnregisteredFieldThrowsException() {
        FtQueryNode root = FtQueryNode.eq("unknown_field", "value");
        FtQueryBuildRequest request = FtQueryBuildRequest.of(root);
        
        FtQueryException ex = assertThrows(FtQueryException.class, () -> service.build(request));
        assertEquals("UNREGISTERED_FIELD", ex.getErrorCode());
    }

    @Test
    void testDepthExceededThrowsException() {
        FtQueryNode deep = FtQueryNode.eq("user_id", 1L);
        for (int i = 0; i <= FtQueryValidator.MAX_DEPTH; i++) {
            deep = FtQueryNode.not(deep);
        }
        FtQueryBuildRequest request = FtQueryBuildRequest.of(deep);
        
        FtQueryException ex = assertThrows(FtQueryException.class, () -> service.build(request));
        assertEquals("DEPTH_EXCEEDED", ex.getErrorCode());
    }

    @Test
    void testUnknownOperatorThrowsException() {
        FtQueryException ex = assertThrows(FtQueryException.class,
                () -> FtQueryOperator.fromString("INVALID_OP"));
        assertEquals("UNKNOWN_OPERATOR", ex.getErrorCode());
    }

    @Test
    void testNotWithoutChildThrowsException() {
        FtQueryException ex = assertThrows(FtQueryException.class,
                () -> FtQueryNode.logical(FtQueryOperator.NOT, List.of()));
        assertEquals("INVALID_NOT", ex.getErrorCode());
    }

    @Test
    void testNullValueThrowsException() {
        FtQueryNode root = FtQueryNode.comparison(FtQueryOperator.EQ, "user_name", null);
        FtQueryBuildRequest request = FtQueryBuildRequest.of(root);
        
        FtQueryException ex = assertThrows(FtQueryException.class, () -> service.build(request));
        assertEquals("NULL_VALUE", ex.getErrorCode());
    }

    @Test
    void testEmptyInListThrowsException() {
        FtQueryNode root = FtQueryNode.in("region_code", List.of());
        FtQueryBuildRequest request = FtQueryBuildRequest.of(root);
        
        FtQueryException ex = assertThrows(FtQueryException.class, () -> service.build(request));
        assertEquals("EMPTY_IN_LIST", ex.getErrorCode());
    }

    @Test
    void testValidateOnlySuccess() {
        FtQueryNode root = FtQueryNode.and(
                FtQueryNode.eq("user_status", "active"),
                FtQueryNode.gte("user_age", 18)
        );
        assertDoesNotThrow(() -> service.validateOnly(root));
    }

    @Test
    void testFieldNameCaseInsensitive() {
        FtQueryNode root = FtQueryNode.eq("User_Name", "Alice");
        FtQueryBuildRequest request = FtQueryBuildRequest.of(root);
        
        FtQueryBuildResult result = service.build(request);
        assertTrue(result.query().startsWith("user_name"));
    }

    @Test
    void testContainsForNonStringFieldThrows() {
        FtQueryNode root = FtQueryNode.contains("user_age", "value");
        FtQueryBuildRequest request = FtQueryBuildRequest.of(root);
        
        FtQueryException ex = assertThrows(FtQueryException.class, () -> service.build(request));
        assertEquals("INVALID_OPERATOR_FOR_TYPE", ex.getErrorCode());
    }

    @Test
    void testNullRootThrowsException() {
        FtQueryBuildRequest request = FtQueryBuildRequest.of(null);
        FtQueryException ex = assertThrows(FtQueryException.class, () -> service.build(request));
        assertEquals("NULL_ROOT", ex.getErrorCode());
    }

    @Test
    void testUnknownDialectThrowsException() {
        FtQueryNode root = FtQueryNode.eq("user_name", "Alice");
        FtQueryBuildRequest request = new FtQueryBuildRequest(root, "UNKNOWN");
        
        FtQueryException ex = assertThrows(FtQueryException.class, () -> service.build(request));
        assertEquals("UNKNOWN_DIALECT", ex.getErrorCode());
    }
}
