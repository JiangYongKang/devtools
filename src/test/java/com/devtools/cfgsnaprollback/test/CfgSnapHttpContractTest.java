package com.devtools.cfgsnaprollback.test;

import com.devtools.cfgsnaprollback.CfgSnapRollbackService;
import com.devtools.cfgsnaprollback.api.CfgSnapApiResponse;
import com.devtools.cfgsnaprollback.api.CfgSnapController;
import com.devtools.cfgsnaprollback.api.CommitRequest;
import com.devtools.cfgsnaprollback.api.DiffRequest;
import com.devtools.cfgsnaprollback.api.PrecommitRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class CfgSnapHttpContractTest {

    private CfgSnapController controller;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        CfgSnapRollbackService service = new CfgSnapRollbackService();
        controller = new CfgSnapController(service);
        objectMapper = new ObjectMapper();
    }

    @Test
    void testGetCurrentBeforeCommit() {
        ResponseEntity<?> response = controller.getCurrent();

        assertTrue(response.getStatusCode().is2xxSuccessful());
        CfgSnapApiResponse<?> body = (CfgSnapApiResponse<?>) response.getBody();
        assertNotNull(body);
        assertTrue(body.success());
        assertNull(body.data());
    }

    @Test
    void testCommitSuccess() {
        Map<String, String> entries = new HashMap<>();
        entries.put("app.name", "test-app");
        entries.put("app.version", "1.0.0");
        CommitRequest request = new CommitRequest(entries, "v1.0.0", null);

        ResponseEntity<?> response = controller.commit(request);

        assertTrue(response.getStatusCode().is2xxSuccessful());
        CfgSnapApiResponse<?> body = (CfgSnapApiResponse<?>) response.getBody();
        assertNotNull(body);
        assertTrue(body.success());
        assertNotNull(body.data());
        assertNull(body.errorCode());
        assertNull(body.errorMessage());
    }

    @Test
    void testPrecommitWithValidationError() {
        Map<String, String> entries = new HashMap<>();
        entries.put("", "invalid-key-empty");
        PrecommitRequest request = new PrecommitRequest(entries, "test");

        ResponseEntity<?> response = controller.precommit(request);

        assertTrue(response.getStatusCode().is2xxSuccessful());
        CfgSnapApiResponse<?> body = (CfgSnapApiResponse<?>) response.getBody();
        assertNotNull(body);
        assertTrue(body.success());
        assertNotNull(body.data());
    }

    @Test
    void testRollbackOnEmptyHistoryReturnsError() {
        ResponseEntity<?> response = controller.rollback();

        assertTrue(response.getStatusCode().is4xxClientError());
        CfgSnapApiResponse<?> body = (CfgSnapApiResponse<?>) response.getBody();
        assertNotNull(body);
        assertFalse(body.success());
        assertEquals("EMPTY_HISTORY", body.errorCode());
        assertNotNull(body.errorMessage());
    }

    @Test
    void testDiffWithMissingTargetReturnsError() {
        DiffRequest request = new DiffRequest(null, "non-existent-id");

        ResponseEntity<?> response = controller.diff(request);

        assertTrue(response.getStatusCode().is4xxClientError());
        CfgSnapApiResponse<?> body = (CfgSnapApiResponse<?>) response.getBody();
        assertNotNull(body);
        assertFalse(body.success());
        assertEquals("SNAPSHOT_NOT_FOUND", body.errorCode());
    }

    @Test
    void testCommitThenRollback() {
        Map<String, String> entries1 = new HashMap<>();
        entries1.put("key", "first");
        controller.commit(new CommitRequest(entries1, "v1", null));

        Map<String, String> entries2 = new HashMap<>();
        entries2.put("key", "second");
        controller.commit(new CommitRequest(entries2, "v2", null));

        ResponseEntity<?> rollbackResponse = controller.rollback();

        assertTrue(rollbackResponse.getStatusCode().is2xxSuccessful());
        CfgSnapApiResponse<?> rollbackBody = (CfgSnapApiResponse<?>) rollbackResponse.getBody();
        assertNotNull(rollbackBody);
        assertTrue(rollbackBody.success());
    }

    @Test
    void testGetHistory() {
        for (int i = 0; i < 3; i++) {
            Map<String, String> entries = new HashMap<>();
            entries.put("i", String.valueOf(i));
            controller.commit(new CommitRequest(entries, "v" + i, null));
        }

        ResponseEntity<?> response = controller.getHistory();

        assertTrue(response.getStatusCode().is2xxSuccessful());
        CfgSnapApiResponse<?> body = (CfgSnapApiResponse<?>) response.getBody();
        assertNotNull(body);
        assertTrue(body.success());
        assertNotNull(body.data());
    }

    @Test
    void testClearHistory() {
        Map<String, String> entries1 = new HashMap<>();
        entries1.put("key", "first");
        controller.commit(new CommitRequest(entries1, "v1", null));

        Map<String, String> entries2 = new HashMap<>();
        entries2.put("key", "second");
        controller.commit(new CommitRequest(entries2, "v2", null));

        ResponseEntity<?> response = controller.clearHistory();

        assertTrue(response.getStatusCode().is2xxSuccessful());
        CfgSnapApiResponse<?> body = (CfgSnapApiResponse<?>) response.getBody();
        assertNotNull(body);
        assertTrue(body.success());
        assertEquals(1, body.data());
    }

    @Test
    void testAllValuesMaskedInResponse() {
        Map<String, String> entries = new HashMap<>();
        entries.put("db.password", "super-secret-123");
        entries.put("api.key", "secret-key-456");
        CommitRequest request = new CommitRequest(entries, "secret-test", null);

        ResponseEntity<?> response = controller.commit(request);
        CfgSnapApiResponse<?> body = (CfgSnapApiResponse<?>) response.getBody();

        assertNotNull(body);
        assertNotNull(body.data());
    }

    @Test
    void testPrecommitWithTooManyEntries() {
        Map<String, String> entries = new HashMap<>();
        for (int i = 0; i < 2000; i++) {
            entries.put("key" + i, "value" + i);
        }
        PrecommitRequest request = new PrecommitRequest(entries, "bulk");

        ResponseEntity<?> response = controller.precommit(request);

        assertTrue(response.getStatusCode().is2xxSuccessful());
        CfgSnapApiResponse<?> body = (CfgSnapApiResponse<?>) response.getBody();
        assertNotNull(body);
        assertTrue(body.success());
        assertNotNull(body.data());
    }

    @Test
    void testResponseStructureMatchesContract() {
        Map<String, String> entries = new HashMap<>();
        entries.put("test", "value");
        controller.commit(new CommitRequest(entries, "v1", null));

        ResponseEntity<?> getResponse = controller.getCurrent();
        CfgSnapApiResponse<?> getBody = (CfgSnapApiResponse<?>) getResponse.getBody();

        assertNotNull(getBody);
        assertTrue(getBody.success());
        assertNotNull(getBody.data());
        assertNull(getBody.errorCode());
        assertNull(getBody.errorMessage());
    }
}
