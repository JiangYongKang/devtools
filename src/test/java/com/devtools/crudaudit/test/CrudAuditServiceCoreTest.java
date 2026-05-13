package com.devtools.crudaudit.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.crudaudit.AuditConfig;
import com.devtools.crudaudit.AuditFieldConfig;
import com.devtools.crudaudit.ClockSource;
import com.devtools.crudaudit.CrudAuditException;
import com.devtools.crudaudit.CrudAuditService;
import com.devtools.crudaudit.IdentityResolver;

class CrudAuditServiceCoreTest {

    private IdentityResolver.FixedIdentityResolver identityResolver;
    private ClockSource.FixedClockSource clockSource;
    private CrudAuditService service;

    @BeforeEach
    void setUp() {
        identityResolver = new IdentityResolver.FixedIdentityResolver();
        clockSource = new ClockSource.FixedClockSource(Instant.parse("2024-06-15T10:30:00Z"), ZoneId.of("UTC"));
        service = new CrudAuditService(clockSource, identityResolver);
    }

    @Test
    void testCreateFillNullStrategy() {
        identityResolver.setUser("user-1001");
        Map<String, Object> entity = new LinkedHashMap<>();
        entity.put("name", "test-product");
        entity.put("price", 99.99);

        List<Map<String, Object>> entities = List.of(entity);
        List<Map<String, Object>> results = service.fillBatch(entities, "CREATE", "FILL_NULL");

        assertNotNull(results);
        assertEquals(1, results.size());
        Map<String, Object> result = results.get(0);
        assertEquals("user-1001", result.get(AuditFieldConfig.CREATED_BY.fieldName()));
        assertEquals("user-1001", result.get(AuditFieldConfig.UPDATED_BY.fieldName()));
        assertEquals(clockSource.now().toEpochMilli(), result.get(AuditFieldConfig.CREATED_AT.fieldName()));
        assertEquals(clockSource.now().toEpochMilli(), result.get(AuditFieldConfig.UPDATED_AT.fieldName()));
        assertEquals("CREATE:FILL_NULL", result.get(AuditFieldConfig.OP_MODE.fieldName()));
        assertEquals("UTC", result.get(AuditFieldConfig.TZ_OFFSET.fieldName()));
        assertEquals("USER", result.get(AuditFieldConfig.AUTH_SOURCE.fieldName()));
        assertEquals(AuditConfig.VERSION, result.get(AuditFieldConfig.FILL_VERSION.fieldName()));
    }

    @Test
    void testUpdateForceOverwriteStrategy() {
        identityResolver.setUser("user-2002");
        Map<String, Object> entity = new LinkedHashMap<>();
        entity.put("id", 123L);
        entity.put("name", "old-name");
        entity.put(AuditFieldConfig.CREATED_BY.fieldName(), "original-creator");
        entity.put(AuditFieldConfig.CREATED_AT.fieldName(), 1700000000000L);
        entity.put(AuditFieldConfig.UPDATED_BY.fieldName(), "old-updater");
        entity.put(AuditFieldConfig.UPDATED_AT.fieldName(), 1700000000000L);

        List<Map<String, Object>> entities = List.of(entity);
        List<Map<String, Object>> results = service.fillBatch(entities, "UPDATE", "FORCE_OVERWRITE");

        Map<String, Object> result = results.get(0);
        assertEquals("original-creator", result.get(AuditFieldConfig.CREATED_BY.fieldName()));
        assertEquals(1700000000000L, result.get(AuditFieldConfig.CREATED_AT.fieldName()));
        assertEquals("user-2002", result.get(AuditFieldConfig.UPDATED_BY.fieldName()));
        assertEquals(clockSource.now().toEpochMilli(), result.get(AuditFieldConfig.UPDATED_AT.fieldName()));
        assertEquals("UPDATE:FORCE_OVERWRITE", result.get(AuditFieldConfig.OP_MODE.fieldName()));
    }

    @Test
    void testCreateFillNullDoesNotOverwriteExistingValues() {
        identityResolver.setUser("user-3003");
        Map<String, Object> entity = new LinkedHashMap<>();
        entity.put(AuditFieldConfig.CREATED_BY.fieldName(), "pre-filled-creator");
        entity.put(AuditFieldConfig.CREATED_AT.fieldName(), 1600000000000L);

        List<Map<String, Object>> entities = List.of(entity);
        List<Map<String, Object>> results = service.fillBatch(entities, "CREATE", "FILL_NULL");

        Map<String, Object> result = results.get(0);
        assertEquals("pre-filled-creator", result.get(AuditFieldConfig.CREATED_BY.fieldName()));
        assertEquals(1600000000000L, result.get(AuditFieldConfig.CREATED_AT.fieldName()));
    }

    @Test
    void testDeleteOperationSetsDeletedFlag() {
        identityResolver.setUser("user-4004");
        Map<String, Object> entity = new LinkedHashMap<>();
        entity.put("id", "doc-999");

        List<Map<String, Object>> entities = List.of(entity);
        List<Map<String, Object>> results = service.fillBatch(entities, "DELETE", "FILL_NULL");

        Map<String, Object> result = results.get(0);
        assertEquals(true, result.get(AuditFieldConfig.DELETED.fieldName()));
        assertEquals("user-4004", result.get(AuditFieldConfig.DELETED_BY.fieldName()));
        assertEquals(clockSource.now().toEpochMilli(), result.get(AuditFieldConfig.DELETED_AT.fieldName()));
        assertEquals("DELETE:FILL_NULL", result.get(AuditFieldConfig.OP_MODE.fieldName()));
    }

    @Test
    void testSystemIdentityFill() {
        identityResolver.setSystem();
        Map<String, Object> entity = new LinkedHashMap<>();
        entity.put("jobName", "nightly-cleanup");

        List<Map<String, Object>> entities = List.of(entity);
        List<Map<String, Object>> results = service.fillBatch(entities, "UPDATE", "FILL_NULL");

        Map<String, Object> result = results.get(0);
        assertEquals(AuditConfig.SYSTEM_IDENTITY, result.get(AuditFieldConfig.UPDATED_BY.fieldName()));
        assertEquals("SYSTEM", result.get(AuditFieldConfig.AUTH_SOURCE.fieldName()));
    }

    @Test
    void testIdentityMissingThrowsException() {
        identityResolver.setAnonymous();
        Map<String, Object> entity = new LinkedHashMap<>();
        entity.put("name", "test");

        List<Map<String, Object>> entities = List.of(entity);
        CrudAuditException exception = assertThrows(CrudAuditException.class,
                () -> service.fillBatch(entities, "CREATE", "FILL_NULL"));
        assertEquals("IDENTITY_MISSING", exception.getErrorCode());
    }

    @Test
    void testInvalidStrategyThrowsException() {
        identityResolver.setUser("user-5005");
        Map<String, Object> entity = new LinkedHashMap<>();
        List<Map<String, Object>> entities = List.of(entity);

        CrudAuditException exception = assertThrows(CrudAuditException.class,
                () -> service.fillBatch(entities, "CREATE", "INVALID_STRATEGY"));
        assertEquals("STRATEGY_INVALID", exception.getErrorCode());
    }

    @Test
    void testInvalidOpTypeThrowsException() {
        identityResolver.setUser("user-6006");
        Map<String, Object> entity = new LinkedHashMap<>();
        List<Map<String, Object>> entities = List.of(entity);

        CrudAuditException exception = assertThrows(CrudAuditException.class,
                () -> service.fillBatch(entities, "READ", "FILL_NULL"));
        assertEquals("OP_TYPE_INVALID", exception.getErrorCode());
    }

    @Test
    void testEmptyStringTreatedAsNullInFillNull() {
        identityResolver.setUser("user-7007");
        Map<String, Object> entity = new LinkedHashMap<>();
        entity.put(AuditFieldConfig.CREATED_BY.fieldName(), "");
        entity.put(AuditFieldConfig.CREATED_AT.fieldName(), "");

        List<Map<String, Object>> entities = List.of(entity);
        List<Map<String, Object>> results = service.fillBatch(entities, "CREATE", "FILL_NULL");

        Map<String, Object> result = results.get(0);
        assertEquals("user-7007", result.get(AuditFieldConfig.CREATED_BY.fieldName()));
        assertEquals(clockSource.now().toEpochMilli(), result.get(AuditFieldConfig.CREATED_AT.fieldName()));
    }

    @Test
    void testForceOverwriteOverwritesEmptyString() {
        identityResolver.setUser("user-8008");
        Map<String, Object> entity = new LinkedHashMap<>();
        entity.put(AuditFieldConfig.UPDATED_BY.fieldName(), "old-user");

        List<Map<String, Object>> entities = List.of(entity);
        List<Map<String, Object>> results = service.fillBatch(entities, "UPDATE", "FORCE_OVERWRITE");

        Map<String, Object> result = results.get(0);
        assertEquals("user-8008", result.get(AuditFieldConfig.UPDATED_BY.fieldName()));
    }
}
