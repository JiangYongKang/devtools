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
import com.devtools.crudaudit.ClockSource;
import com.devtools.crudaudit.CrudAuditException;
import com.devtools.crudaudit.CrudAuditService;
import com.devtools.crudaudit.IdentityResolver;

class CrudAuditBoundaryTest {

    private IdentityResolver.FixedIdentityResolver identityResolver;
    private ClockSource.FixedClockSource clockSource;
    private CrudAuditService service;

    @BeforeEach
    void setUp() {
        identityResolver = new IdentityResolver.FixedIdentityResolver();
        clockSource = new ClockSource.FixedClockSource(Instant.parse("2024-06-15T10:30:00Z"), ZoneId.of("UTC"));
        service = new CrudAuditService(clockSource, identityResolver);
        identityResolver.setUser("boundary-user");
    }

    @Test
    void testBatchSizeExceededThrowsException() {
        List<Map<String, Object>> entities = new ArrayList<>();
        for (long i = 0; i <= AuditConfig.MAX_BATCH_SIZE; i++) {
            entities.add(new LinkedHashMap<>());
        }

        CrudAuditException exception = assertThrows(CrudAuditException.class,
                () -> service.fillBatch(entities, "CREATE", "FILL_NULL"));
        assertEquals("BATCH_SIZE_EXCEEDED", exception.getErrorCode());
        assertEquals(AuditConfig.MAX_BATCH_SIZE + 1, exception.getActualValue());
        assertEquals(AuditConfig.MAX_BATCH_SIZE, exception.getLimitValue());
    }

    @Test
    void testMaxBatchSizeAllowed() {
        List<Map<String, Object>> entities = new ArrayList<>();
        for (long i = 0; i < AuditConfig.MAX_BATCH_SIZE; i++) {
            Map<String, Object> entity = new LinkedHashMap<>();
            entity.put("idx", i);
            entities.add(entity);
        }

        List<Map<String, Object>> results = service.fillBatch(entities, "CREATE", "FILL_NULL");
        assertNotNull(results);
        assertEquals((int) AuditConfig.MAX_BATCH_SIZE, results.size());
        for (Map<String, Object> result : results) {
            assertNotNull(result.get("createdBy"));
        }
    }

    @Test
    void testDepthExceededThrowsException() {
        Map<String, Object> deepEntity = new LinkedHashMap<>();
        Map<String, Object> current = deepEntity;
        for (int i = 0; i <= AuditConfig.MAX_NESTED_DEPTH; i++) {
            Map<String, Object> next = new LinkedHashMap<>();
            current.put("level" + i, next);
            current = next;
        }

        List<Map<String, Object>> entities = List.of(deepEntity);
        CrudAuditException exception = assertThrows(CrudAuditException.class,
                () -> service.fillBatch(entities, "CREATE", "FILL_NULL"));
        assertEquals("DEPTH_EXCEEDED", exception.getErrorCode());
    }

    @Test
    void testMaxDepthAllowed() {
        Map<String, Object> deepEntity = new LinkedHashMap<>();
        Map<String, Object> current = deepEntity;
        for (int i = 0; i < AuditConfig.MAX_NESTED_DEPTH; i++) {
            Map<String, Object> next = new LinkedHashMap<>();
            current.put("level" + i, next);
            current = next;
        }

        List<Map<String, Object>> entities = List.of(deepEntity);
        List<Map<String, Object>> results = service.fillBatch(entities, "CREATE", "FILL_NULL");
        assertNotNull(results);
        assertEquals(1, results.size());
    }

    @Test
    void testMapKeysExceededThrowsException() {
        Map<String, Object> largeMapEntity = new LinkedHashMap<>();
        for (int i = 0; i <= AuditConfig.MAX_MAP_KEYS; i++) {
            largeMapEntity.put("key" + i, "value" + i);
        }

        List<Map<String, Object>> entities = List.of(largeMapEntity);
        CrudAuditException exception = assertThrows(CrudAuditException.class,
                () -> service.fillBatch(entities, "CREATE", "FILL_NULL"));
        assertEquals("MAP_KEYS_EXCEEDED", exception.getErrorCode());
    }

    @Test
    void testCyclicReferenceThrowsException() {
        Map<String, Object> entityA = new LinkedHashMap<>();
        Map<String, Object> entityB = new LinkedHashMap<>();
        entityA.put("refToB", entityB);
        entityB.put("refToA", entityA);

        List<Map<String, Object>> entities = List.of(entityA);
        CrudAuditException exception = assertThrows(CrudAuditException.class,
                () -> service.fillBatch(entities, "CREATE", "FILL_NULL"));
        assertEquals("CYCLE_DETECTED", exception.getErrorCode());
    }

    @Test
    void testSelfReferenceThrowsException() {
        Map<String, Object> entity = new LinkedHashMap<>();
        entity.put("self", entity);

        List<Map<String, Object>> entities = List.of(entity);
        CrudAuditException exception = assertThrows(CrudAuditException.class,
                () -> service.fillBatch(entities, "CREATE", "FILL_NULL"));
        assertEquals("CYCLE_DETECTED", exception.getErrorCode());
    }

    @Test
    void testNullEntitiesListThrowsException() {
        CrudAuditException exception = assertThrows(CrudAuditException.class,
                () -> service.fillBatch(null, "CREATE", "FILL_NULL"));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testNullEntityInBatchReturnsNull() {
        List<Map<String, Object>> entities = new ArrayList<>();
        Map<String, Object> validEntity = new LinkedHashMap<>();
        validEntity.put("name", "valid");
        entities.add(validEntity);
        entities.add(null);

        List<Map<String, Object>> results = service.fillBatch(entities, "CREATE", "FILL_NULL");
        assertNotNull(results);
        assertEquals(2, results.size());
        assertNotNull(results.get(0));
        assertEquals(null, results.get(1));
    }

    @Test
    void testNestedListTraversal() {
        Map<String, Object> entity = new LinkedHashMap<>();
        List<Map<String, Object>> items = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("itemId", i);
            items.add(item);
        }
        entity.put("items", items);

        List<Map<String, Object>> entities = List.of(entity);
        List<Map<String, Object>> results = service.fillBatch(entities, "CREATE", "FILL_NULL");

        assertNotNull(results);
        Map<String, Object> result = results.get(0);
        assertNotNull(result.get("createdBy"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> resultItems = (List<Map<String, Object>>) result.get("items");
        assertEquals(3, resultItems.size());
    }
}
