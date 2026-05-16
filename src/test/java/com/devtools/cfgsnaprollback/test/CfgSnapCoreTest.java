package com.devtools.cfgsnaprollback.test;

import com.devtools.cfgsnaprollback.CfgSnapshot;
import com.devtools.cfgsnaprollback.CfgSnapRollbackException;
import com.devtools.cfgsnaprollback.CfgSnapRollbackService;
import com.devtools.cfgsnaprollback.DiffResult;
import com.devtools.cfgsnaprollback.ValidationResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class CfgSnapCoreTest {

    private CfgSnapRollbackService service;

    @BeforeEach
    void setUp() {
        service = new CfgSnapRollbackService();
    }

    @Test
    void testFirstCommit() {
        Map<String, String> entries = new HashMap<>();
        entries.put("db.url", "jdbc:mysql://localhost:3306/test");
        entries.put("db.user", "admin");

        CfgSnapshot snapshot = service.commit(entries, "v1.0.0", null);

        assertNotNull(snapshot);
        assertEquals("v1.0.0", snapshot.label());
        assertEquals(2, snapshot.entryCount());
        assertEquals(snapshot, service.getCurrentSnapshot());
        assertTrue(service.getHistory().isEmpty());
    }

    @Test
    void testPrecommitSuccess() {
        Map<String, String> entries = new HashMap<>();
        entries.put("valid.key", "valid.value");

        ValidationResult result = service.precommit(entries, "test");

        assertTrue(result.valid());
        assertNull(result.errorCode());
    }

    @Test
    void testPrecommitWithBlankKeyFails() {
        Map<String, String> entries = new HashMap<>();
        entries.put("", "value");

        ValidationResult result = service.precommit(entries, "test");

        assertFalse(result.valid());
        assertEquals("VALIDATION_FAILED", result.errorCode());
        assertFalse(result.fieldErrors().isEmpty());
    }

    @Test
    void testPrecommitWithTooManyEntriesFails() {
        Map<String, String> entries = new HashMap<>();
        for (int i = 0; i < CfgSnapshot.MAX_ENTRIES + 1; i++) {
            entries.put("key" + i, "value" + i);
        }

        ValidationResult result = service.precommit(entries, "test");

        assertFalse(result.valid());
        assertEquals("TOO_MANY_ENTRIES", result.errorCode());
    }

    @Test
    void testCommitWithVersionConflict() {
        Map<String, String> entries1 = new HashMap<>();
        entries1.put("key", "value1");
        CfgSnapshot first = service.commit(entries1, "v1", null);

        Map<String, String> entries2 = new HashMap<>();
        entries2.put("key", "value2");
        service.commit(entries2, "v2", null);

        Map<String, String> entries3 = new HashMap<>();
        entries3.put("key", "value3");

        assertThrows(CfgSnapRollbackException.class,
            () -> service.commit(entries3, "v3", first.snapshotId()),
            "Expected VERSION_CONFLICT but didn't throw");
    }

    @Test
    void testSuccessfulRollback() {
        Map<String, String> entries1 = new HashMap<>();
        entries1.put("key", "value1");
        CfgSnapshot first = service.commit(entries1, "v1", null);

        Map<String, String> entries2 = new HashMap<>();
        entries2.put("key", "value2");
        service.commit(entries2, "v2", null);

        assertEquals(1, service.getHistory().size());

        CfgSnapshot rolledBack = service.rollback();

        assertEquals(first.snapshotId(), rolledBack.snapshotId());
        assertEquals("value1", service.getCurrentSnapshot().entries().get("key"));
        assertTrue(service.getHistory().isEmpty());
    }

    @Test
    void testRollbackOnEmptyHistoryThrows() {
        assertThrows(CfgSnapRollbackException.class,
            () -> service.rollback(),
            "Expected EMPTY_HISTORY but didn't throw");
    }

    @Test
    void testDiffAddModifyDelete() {
        Map<String, String> entries1 = new HashMap<>();
        entries1.put("a", "1");
        entries1.put("b", "2");
        CfgSnapshot first = service.commit(entries1, "v1", null);

        Map<String, String> entries2 = new HashMap<>();
        entries2.put("b", "22");
        entries2.put("c", "3");
        CfgSnapshot second = service.commit(entries2, "v2", null);

        DiffResult diff = service.diff(first.snapshotId(), second.snapshotId());

        assertEquals(3, diff.totalHunks());
        assertEquals(1, diff.addCount());
        assertEquals(1, diff.modifyCount());
        assertEquals(1, diff.deleteCount());
    }

    @Test
    void testExportMaskedMasksValues() {
        Map<String, String> entries = new HashMap<>();
        entries.put("secret.key", "my-secret-value-123");
        CfgSnapshot snapshot = service.commit(entries, "v1", null);

        CfgSnapshot masked = service.exportMasked(snapshot.snapshotId());

        assertEquals("******", masked.entries().get("secret.key"));
        assertEquals(snapshot.snapshotId(), masked.snapshotId());
    }

    @Test
    void testHistoryStackTruncatesAtMaxDepth() {
        for (int i = 0; i < CfgSnapRollbackService.MAX_HISTORY_DEPTH + 5; i++) {
            Map<String, String> entries = new HashMap<>();
            entries.put("counter", String.valueOf(i));
            service.commit(entries, "v" + i, null);
        }

        assertEquals(CfgSnapRollbackService.MAX_HISTORY_DEPTH, service.getHistory().size());
    }

    @Test
    void testClearHistory() {
        Map<String, String> entries1 = new HashMap<>();
        entries1.put("key", "value1");
        service.commit(entries1, "v1", null);

        Map<String, String> entries2 = new HashMap<>();
        entries2.put("key", "value2");
        service.commit(entries2, "v2", null);

        assertEquals(1, service.getHistory().size());

        int cleared = service.clearHistory();

        assertEquals(1, cleared);
        assertTrue(service.getHistory().isEmpty());
        assertNotNull(service.getCurrentSnapshot());
    }

    @Test
    void testMultipleRollbacks() {
        Map<String, String> entries1 = new HashMap<>();
        entries1.put("key", "v1");
        service.commit(entries1, "v1", null);

        Map<String, String> entries2 = new HashMap<>();
        entries2.put("key", "v2");
        service.commit(entries2, "v2", null);

        Map<String, String> entries3 = new HashMap<>();
        entries3.put("key", "v3");
        service.commit(entries3, "v3", null);

        assertEquals(2, service.getHistory().size());

        CfgSnapshot roll1 = service.rollback();
        assertEquals("v2", roll1.label());

        CfgSnapshot roll2 = service.rollback();
        assertEquals("v1", roll2.label());

        assertTrue(service.getHistory().isEmpty());
    }
}
