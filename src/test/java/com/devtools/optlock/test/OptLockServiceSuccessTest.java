package com.devtools.optlock.test;

import com.devtools.optlock.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class OptLockServiceSuccessTest {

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
    void testSingleSuccessSubmitIntegerVersion() {
        String key = "entity-001";
        versionTable.set(key, 1);

        OptLockRequest req = new OptLockRequest(key, 1, 2, null);
        OptLockBatchResult result = service.batchSubmit(
                new OptLockBatchRequest(List.of(req)));

        assertTrue(result.allSuccess());
        assertEquals(1, result.totalCount());
        assertEquals(1, result.successCount());
        assertEquals(0, result.conflictCount());
        assertEquals(0, result.errorCount());
        
        OptLockResult item = result.items().get(0);
        assertTrue(item.success());
        assertEquals(1, item.currentVersion());
        assertEquals(1, item.expectVersion());
        assertEquals(2, item.committedVersion());
        
        assertEquals(2, versionTable.getCurrentVersion(key).orElse(null));
    }

    @Test
    void testSingleSuccessSubmitLongVersion() {
        String key = "entity-002";
        versionTable.set(key, 100L);

        OptLockRequest req = new OptLockRequest(key, 100L, 200L, null);
        OptLockBatchResult result = service.batchSubmit(
                new OptLockBatchRequest(List.of(req)));

        assertTrue(result.allSuccess());
        assertEquals(200L, versionTable.getCurrentVersion(key).orElse(null));
    }

    @Test
    void testSingleSuccessSubmitStringVersion() {
        String key = "entity-003";
        versionTable.set(key, "v1");

        OptLockRequest req = new OptLockRequest(key, "v1", "v2", null);
        OptLockBatchResult result = service.batchSubmit(
                new OptLockBatchRequest(List.of(req)));

        assertTrue(result.allSuccess());
        assertEquals("v2", versionTable.getCurrentVersion(key).orElse(null));
    }

    @Test
    void testBatchAllSuccess() {
        String key1 = "batch-001";
        String key2 = "batch-002";
        versionTable.set(key1, 1);
        versionTable.set(key2, 10L);

        OptLockRequest req1 = new OptLockRequest(key1, 1, 2, null);
        OptLockRequest req2 = new OptLockRequest(key2, 10L, 20L, null);
        OptLockBatchResult result = service.batchSubmit(
                new OptLockBatchRequest(List.of(req1, req2)));

        assertTrue(result.allSuccess());
        assertEquals(2, result.totalCount());
        assertEquals(2, result.successCount());
        
        assertEquals(2, versionTable.getCurrentVersion(key1).orElse(null));
        assertEquals(20L, versionTable.getCurrentVersion(key2).orElse(null));
    }

    @Test
    void testIntegerAndLongValueEquality() {
        String key = "entity-cross-type";
        versionTable.set(key, 1);

        OptLockRequest req = new OptLockRequest(key, 1L, 2, null);
        OptLockBatchResult result = service.batchSubmit(
                new OptLockBatchRequest(List.of(req)));

        assertTrue(result.allSuccess());
        assertEquals(2, versionTable.getCurrentVersion(key).orElse(null));
    }

    @Test
    void testExtractVersionFromPayload() {
        Map<String, Object> payload = Map.of(
                "id", "entity-004",
                "version", 5,
                "name", "Test"
        );

        Optional<Object> extracted = service.extractVersionFromPayload(payload);

        assertTrue(extracted.isPresent());
        assertEquals(5, extracted.get());
    }

    @Test
    void testAutoIncrementNextVersion() {
        String key = "auto-increment";
        versionTable.set(key, 10);

        OptLockRequest req = new OptLockRequest(key, 10, null, null);
        OptLockBatchResult result = service.batchSubmit(
                new OptLockBatchRequest(List.of(req)));

        assertTrue(result.allSuccess());
        assertEquals(11, versionTable.getCurrentVersion(key).orElse(null));
    }

    @Test
    void testAutoIncrementStringVersion() {
        String key = "auto-str";
        versionTable.set(key, "v2024");

        OptLockRequest req = new OptLockRequest(key, "v2024", null, null);
        OptLockBatchResult result = service.batchSubmit(
                new OptLockBatchRequest(List.of(req)));

        assertTrue(result.allSuccess());
        assertEquals("v2024-next", versionTable.getCurrentVersion(key).orElse(null));
    }

    @Test
    void testVersionComparerEquals() {
        assertTrue(VersionComparer.compareEquals(1, 1L));
        assertTrue(VersionComparer.compareEquals(100, 100));
        assertTrue(VersionComparer.compareEquals("v1", "v1"));
        assertFalse(VersionComparer.compareEquals(1, "1"));
        assertFalse(VersionComparer.compareEquals(null, 1));
        assertTrue(VersionComparer.compareEquals(null, null));
    }

    @Test
    void testVersionComparerCompare() {
        assertEquals(0, VersionComparer.compare(1, 1L));
        assertEquals(-1, VersionComparer.compare(1, 2));
        assertEquals(1, VersionComparer.compare("v2", "v1"));
    }
}
