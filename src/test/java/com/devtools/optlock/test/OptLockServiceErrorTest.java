package com.devtools.optlock.test;

import com.devtools.optlock.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class OptLockServiceErrorTest {

    private OptLockService service;
    private InMemoryVersionTable versionTable;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        versionTable = new InMemoryVersionTable();
        objectMapper = new ObjectMapper();
        service = new OptLockService(versionTable, new VersionPathConfig(), objectMapper);
    }

    @Test
    void testNullRequestThrowsException() {
        OptLockException exception = assertThrows(OptLockException.class,
                () -> service.batchSubmit(null));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testNullItemsThrowsException() {
        OptLockException exception = assertThrows(OptLockException.class,
                () -> service.batchSubmit(new OptLockBatchRequest(null)));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testEmptyItemsThrowsException() {
        OptLockException exception = assertThrows(OptLockException.class,
                () -> service.batchSubmit(new OptLockBatchRequest(List.of())));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testBatchSizeExceededThrowsException() {
        List<OptLockRequest> items = new ArrayList<>();
        for (int i = 0; i < VersionPathConfig.getDefaultMaxBatchSize() + 1; i++) {
            items.add(new OptLockRequest("key-" + i, 1, 2, null));
        }

        OptLockException exception = assertThrows(OptLockException.class,
                () -> service.batchSubmit(new OptLockBatchRequest(items)));
        assertEquals("BATCH_SIZE_EXCEEDED", exception.getErrorCode());
    }

    @Test
    void testVersionConflict() {
        String key = "conflict-001";
        versionTable.set(key, 3);

        OptLockRequest req = new OptLockRequest(key, 1, 2, null);
        OptLockBatchResult result = service.batchSubmit(
                new OptLockBatchRequest(List.of(req)));

        assertFalse(result.allSuccess());
        assertEquals(1, result.totalCount());
        assertEquals(0, result.successCount());
        assertEquals(1, result.conflictCount());
        assertEquals(0, result.errorCount());
        
        OptLockResult item = result.items().get(0);
        assertFalse(item.success());
        assertEquals("VERSION_CONFLICT", item.errorCode());
        assertEquals(3, item.currentVersion());
        assertEquals(1, item.expectVersion());
        
        assertEquals(3, versionTable.getCurrentVersion(key).orElse(null));
    }

    @Test
    void testMissingVersion() {
        String key = "missing-001";

        OptLockRequest req = new OptLockRequest(key, 1, 2, null);
        OptLockBatchResult result = service.batchSubmit(
                new OptLockBatchRequest(List.of(req)));

        assertFalse(result.allSuccess());
        assertEquals(1, result.totalCount());
        assertEquals(1, result.errorCount());
        
        OptLockResult item = result.items().get(0);
        assertFalse(item.success());
        assertEquals("MISSING_VERSION", item.errorCode());
    }

    @Test
    void testIllegalVersionTypeForExpect() {
        String key = "illegal-001";
        versionTable.set(key, 1);

        OptLockRequest req = new OptLockRequest(key, Boolean.TRUE, 2, null);
        OptLockBatchResult result = service.batchSubmit(
                new OptLockBatchRequest(List.of(req)));

        assertFalse(result.allSuccess());
        assertEquals(1, result.errorCount());
        
        OptLockResult item = result.items().get(0);
        assertFalse(item.success());
        assertEquals("ILLEGAL_VERSION_TYPE", item.errorCode());
    }

    @Test
    void testIllegalVersionTypeForNew() {
        String key = "illegal-new-001";
        versionTable.set(key, 1);

        OptLockRequest req = new OptLockRequest(key, 1, Boolean.FALSE, null);
        OptLockBatchResult result = service.batchSubmit(
                new OptLockBatchRequest(List.of(req)));

        assertFalse(result.allSuccess());
        OptLockResult item = result.items().get(0);
        assertEquals("ILLEGAL_VERSION_TYPE", item.errorCode());
    }

    @Test
    void testBatchPartialSuccess() {
        String key1 = "partial-001";
        String key2 = "partial-002";
        String key3 = "partial-003";
        versionTable.set(key1, 1);
        versionTable.set(key2, 1);

        OptLockRequest req1 = new OptLockRequest(key1, 1, 2, null);
        OptLockRequest req2 = new OptLockRequest(key2, 99, 100, null);
        OptLockRequest req3 = new OptLockRequest(key3, 1, 2, null);
        
        OptLockBatchResult result = service.batchSubmit(
                new OptLockBatchRequest(List.of(req1, req2, req3)));

        assertFalse(result.allSuccess());
        assertEquals(3, result.totalCount());
        assertEquals(1, result.successCount());
        assertEquals(1, result.conflictCount());
        assertEquals(1, result.errorCount());
        
        OptLockResult item1 = result.items().get(0);
        OptLockResult item2 = result.items().get(1);
        OptLockResult item3 = result.items().get(2);
        
        assertTrue(item1.success());
        assertFalse(item2.success());
        assertEquals("VERSION_CONFLICT", item2.errorCode());
        assertFalse(item3.success());
        assertEquals("MISSING_VERSION", item3.errorCode());
        
        assertEquals(2, versionTable.getCurrentVersion(key1).orElse(null));
        assertEquals(1, versionTable.getCurrentVersion(key2).orElse(null));
    }

    @Test
    void testBatchAllConflict() {
        String key1 = "all-conflict-001";
        String key2 = "all-conflict-002";
        versionTable.set(key1, 10);
        versionTable.set(key2, 20);

        OptLockRequest req1 = new OptLockRequest(key1, 1, 2, null);
        OptLockRequest req2 = new OptLockRequest(key2, 2, 3, null);
        
        OptLockBatchResult result = service.batchSubmit(
                new OptLockBatchRequest(List.of(req1, req2)));

        assertFalse(result.allSuccess());
        assertEquals(2, result.totalCount());
        assertEquals(0, result.successCount());
        assertEquals(2, result.conflictCount());
        assertEquals(0, result.errorCount());
        
        assertEquals(10, versionTable.getCurrentVersion(key1).orElse(null));
        assertEquals(20, versionTable.getCurrentVersion(key2).orElse(null));
    }

    @Test
    void testDuplicateKeyThrowsException() {
        OptLockRequest req1 = new OptLockRequest("dup-key", 1, 2, null);
        OptLockRequest req2 = new OptLockRequest("dup-key", 1, 2, null);

        OptLockException exception = assertThrows(OptLockException.class,
                () -> service.batchSubmit(new OptLockBatchRequest(List.of(req1, req2))));
        assertEquals("KEY_DUPLICATE", exception.getErrorCode());
    }

    @Test
    void testNestedPathExtractVersion() {
        VersionPathConfig nestedConfig = new VersionPathConfig(
                List.of("metadata", "version"));
        OptLockService nestedService = new OptLockService(
                new InMemoryVersionTable(), nestedConfig, objectMapper);

        Map<String, Object> payload = Map.of(
                "metadata", Map.of(
                        "version", "v1.0",
                        "createdAt", "2024-01-01"
                ),
                "data", Map.of("field", "value")
        );

        Optional<Object> extracted = nestedService.extractVersionFromPayload(payload);
        assertTrue(extracted.isPresent());
        assertEquals("v1.0", extracted.get());
    }

    @Test
    void testNestedPathNotFoundReturnsEmpty() {
        VersionPathConfig nestedConfig = new VersionPathConfig(
                List.of("metadata", "version"));
        OptLockService nestedService = new OptLockService(
                new InMemoryVersionTable(), nestedConfig, objectMapper);

        Map<String, Object> payload = Map.of(
                "data", Map.of("field", "value")
        );

        Optional<Object> extracted = nestedService.extractVersionFromPayload(payload);
        assertFalse(extracted.isPresent());
    }

    @Test
    void testVersionComparerIsValidType() {
        assertTrue(VersionComparer.isValidType(1));
        assertTrue(VersionComparer.isValidType(100L));
        assertTrue(VersionComparer.isValidType("v1"));
        assertFalse(VersionComparer.isValidType(null));
        assertFalse(VersionComparer.isValidType(Boolean.TRUE));
        assertFalse(VersionComparer.isValidType(1.5));
    }

    @Test
    void testVersionComparerGetVersionType() {
        assertEquals(VersionType.INTEGER, VersionComparer.getVersionType(1));
        assertEquals(VersionType.LONG, VersionComparer.getVersionType(1L));
        assertEquals(VersionType.STRING, VersionComparer.getVersionType("v1"));
    }

    @Test
    void testVersionComparerGetVersionTypeThrowsForIllegal() {
        OptLockException exception = assertThrows(OptLockException.class,
                () -> VersionComparer.getVersionType(Boolean.TRUE));
        assertEquals("ILLEGAL_VERSION_TYPE", exception.getErrorCode());
    }

    @Test
    void testVersionComparerGetVersionTypeThrowsForNull() {
        OptLockException exception = assertThrows(OptLockException.class,
                () -> VersionComparer.getVersionType(null));
        assertEquals("MISSING_VERSION", exception.getErrorCode());
    }

    @Test
    void testStringAndIntegerNotEqual() {
        assertFalse(VersionComparer.compareEquals(1, "1"));
        assertFalse(VersionComparer.compareEquals("1", 1));
    }
}
