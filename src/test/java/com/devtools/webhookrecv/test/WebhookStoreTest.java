package com.devtools.webhookrecv.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.webhookrecv.WebhookEndpoint;
import com.devtools.webhookrecv.WebhookException;
import com.devtools.webhookrecv.WebhookRecord;
import com.devtools.webhookrecv.WebhookStore;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

class WebhookStoreTest {

    private WebhookStore store;

    @BeforeEach
    void setUp() {
        store = new WebhookStore();
    }

    @Test
    void testRegisterEndpointSuccess() {
        WebhookEndpoint endpoint = store.registerEndpoint(60L, 100, "test-secret", false);
        assertNotNull(endpoint);
        assertNotNull(endpoint.endpointId());
        assertFalse(endpoint.endpointId().isBlank());
        assertEquals("test-secret", endpoint.secretKey());
        assertFalse(endpoint.verifySignature());
        assertEquals(60 * 60 * 1000L, endpoint.ttlMillis());
        assertEquals(100, endpoint.maxRecords());
        assertFalse(endpoint.isExpired());
    }

    @Test
    void testRegisterEndpointDefaultValues() {
        WebhookEndpoint endpoint = store.registerEndpoint(null, null, null, null);
        assertNotNull(endpoint);
        assertEquals(60 * 60 * 1000L, endpoint.ttlMillis());
        assertEquals(100, endpoint.maxRecords());
        assertNull(endpoint.secretKey());
        assertFalse(endpoint.verifySignature());
    }

    @Test
    void testRegisterEndpointInvalidTtl() {
        WebhookException exception = assertThrows(
                WebhookException.class,
                () -> store.registerEndpoint(0L, 100, "secret", false)
        );
        assertEquals("INVALID_TTL", exception.getErrorCode());
    }

    @Test
    void testRegisterEndpointInvalidTtlTooLarge() {
        WebhookException exception = assertThrows(
                WebhookException.class,
                () -> store.registerEndpoint(2000L, 100, "secret", false)
        );
        assertEquals("INVALID_TTL", exception.getErrorCode());
    }

    @Test
    void testRegisterEndpointInvalidMaxRecords() {
        WebhookException exception = assertThrows(
                WebhookException.class,
                () -> store.registerEndpoint(60L, 0, "secret", false)
        );
        assertEquals("INVALID_MAX_RECORDS", exception.getErrorCode());
    }

    @Test
    void testGetEndpointNotFound() {
        WebhookEndpoint endpoint = store.getEndpoint("non-existent-id");
        assertNull(endpoint);
    }

    @Test
    void testGetEndpointAfterRegister() {
        WebhookEndpoint registered = store.registerEndpoint(60L, 100, "secret", false);
        WebhookEndpoint retrieved = store.getEndpoint(registered.endpointId());
        assertNotNull(retrieved);
        assertEquals(registered.endpointId(), retrieved.endpointId());
        assertEquals(registered.secretKey(), retrieved.secretKey());
    }

    @Test
    void testListEndpointsEmpty() {
        List<WebhookEndpoint> endpoints = store.listEndpoints();
        assertTrue(endpoints.isEmpty());
    }

    @Test
    void testListEndpointsAfterRegister() {
        store.registerEndpoint(60L, 100, "secret1", false);
        store.registerEndpoint(30L, 50, "secret2", true);

        List<WebhookEndpoint> endpoints = store.listEndpoints();
        assertEquals(2, endpoints.size());
    }

    @Test
    void testDeleteEndpoint() {
        WebhookEndpoint endpoint = store.registerEndpoint(60L, 100, "secret", false);
        String id = endpoint.endpointId();

        assertTrue(store.deleteEndpoint(id));
        assertNull(store.getEndpoint(id));
        assertTrue(store.listEndpoints().isEmpty());
    }

    @Test
    void testDeleteEndpointNotFound() {
        assertFalse(store.deleteEndpoint("non-existent-id"));
    }

    @Test
    void testAddRecordSuccess() {
        WebhookEndpoint endpoint = store.registerEndpoint(60L, 100, "secret", false);
        String id = endpoint.endpointId();

        Map<String, String> headers = new HashMap<>();
        headers.put("Content-Type", "application/json");
        headers.put("X-Custom-Header", "value");

        WebhookRecord record = store.addRecord(id, "POST", headers, "{\"event\":\"test\"}");

        assertNotNull(record);
        assertEquals(1, record.sequence());
        assertEquals("POST", record.method());
        assertTrue(record.headers().containsKey("Content-Type"));
        assertEquals("application/json", record.headers().get("Content-Type"));
        assertEquals("{\"event\":\"test\"}", record.rawBody());
        assertFalse(record.bodyTruncated());
        assertNull(record.bodyParseError());
    }

    @Test
    void testAddRecordEndpointNotFound() {
        Map<String, String> headers = new HashMap<>();
        WebhookException exception = assertThrows(
                WebhookException.class,
                () -> store.addRecord("non-existent", "POST", headers, "{}")
        );
        assertEquals("ENDPOINT_NOT_FOUND", exception.getErrorCode());
    }

    @Test
    void testGetRecordsAfterAdd() {
        WebhookEndpoint endpoint = store.registerEndpoint(60L, 100, "secret", false);
        String id = endpoint.endpointId();

        Map<String, String> headers = new HashMap<>();
        store.addRecord(id, "POST", headers, "{\"event\":\"first\"}");
        store.addRecord(id, "POST", headers, "{\"event\":\"second\"}");

        List<WebhookRecord> records = store.getRecords(id);
        assertEquals(2, records.size());
        assertEquals(1, records.get(0).sequence());
        assertEquals(2, records.get(1).sequence());
    }

    @Test
    void testGetRecordsEmpty() {
        WebhookEndpoint endpoint = store.registerEndpoint(60L, 100, "secret", false);
        List<WebhookRecord> records = store.getRecords(endpoint.endpointId());
        assertTrue(records.isEmpty());
    }

    @Test
    void testRecordLimitEviction() {
        WebhookEndpoint endpoint = store.registerEndpoint(60L, 3, "secret", false);
        String id = endpoint.endpointId();

        Map<String, String> headers = new HashMap<>();
        for (int i = 1; i <= 5; i++) {
            store.addRecord(id, "POST", headers, "{\"seq\":" + i + "}");
        }

        List<WebhookRecord> records = store.getRecords(id);
        assertEquals(3, records.size());
        assertEquals(3, records.get(0).sequence());
        assertEquals(4, records.get(1).sequence());
        assertEquals(5, records.get(2).sequence());
    }

    @Test
    void testSensitiveHeadersMasked() {
        WebhookEndpoint endpoint = store.registerEndpoint(60L, 100, "secret", false);
        String id = endpoint.endpointId();

        Map<String, String> headers = new HashMap<>();
        headers.put("Authorization", "Bearer token123");
        headers.put("Cookie", "session=abc");
        headers.put("X-Api-Key", "secret-key");
        headers.put("X-Normal", "value");

        WebhookRecord record = store.addRecord(id, "POST", headers, "{}");

        assertEquals("***", record.headers().get("Authorization"));
        assertEquals("***", record.headers().get("Cookie"));
        assertEquals("***", record.headers().get("X-Api-Key"));
        assertEquals("value", record.headers().get("X-Normal"));
    }

    @Test
    void testInvalidJsonParseError() {
        WebhookEndpoint endpoint = store.registerEndpoint(60L, 100, "secret", false);
        String id = endpoint.endpointId();

        Map<String, String> headers = new HashMap<>();
        WebhookRecord record = store.addRecord(id, "POST", headers, "not valid json");

        assertNotNull(record.bodyParseError());
        assertTrue(record.bodyParseError().startsWith("Not a valid JSON"));
    }

    @Test
    void testEmptyBodyNoParseError() {
        WebhookEndpoint endpoint = store.registerEndpoint(60L, 100, "secret", false);
        String id = endpoint.endpointId();

        Map<String, String> headers = new HashMap<>();
        WebhookRecord record = store.addRecord(id, "POST", headers, "");

        assertNull(record.bodyParseError());
    }

    @Test
    void testNullEndpointIdGet() {
        assertNull(store.getEndpoint(null));
    }

    @Test
    void testBlankEndpointIdGet() {
        assertNull(store.getEndpoint("   "));
    }

    @Test
    void testNullEndpointIdDelete() {
        assertFalse(store.deleteEndpoint(null));
    }

    @Test
    void testAccessSeqIncrements() {
        WebhookEndpoint endpoint = store.registerEndpoint(60L, 100, "secret", false);
        String id = endpoint.endpointId();

        long initialSeq = endpoint.accessSeq().get();
        store.getEndpoint(id);
        store.getEndpoint(id);

        WebhookEndpoint retrieved = store.getEndpoint(id);
        assertTrue(retrieved.accessSeq().get() > initialSeq);
    }

    @Test
    void testNextAccessSeqReturnValue() {
        WebhookEndpoint endpoint = store.registerEndpoint(60L, 100, "secret", false);

        long firstValue = endpoint.nextAccessSeq();
        assertEquals(1, firstValue);

        long secondValue = endpoint.nextAccessSeq();
        assertEquals(2, secondValue);

        long thirdValue = endpoint.nextAccessSeq();
        assertEquals(3, thirdValue);

        assertEquals(3, endpoint.accessSeq().get());
    }

    @Test
    void testWebhookExceptionWithCauseConstructor() {
        RuntimeException cause = new RuntimeException("root cause");
        WebhookException exception = new WebhookException(
                "TEST_ERROR_CODE",
                "test message",
                cause
        );

        assertEquals("TEST_ERROR_CODE", exception.getErrorCode());
        assertEquals("test message", exception.getMessage());
        assertEquals(cause, exception.getCause());
    }

    @Test
    void testWebhookExceptionMessageOnlyConstructor() {
        WebhookException exception = new WebhookException(
                "ANOTHER_ERROR_CODE",
                "another message"
        );

        assertEquals("ANOTHER_ERROR_CODE", exception.getErrorCode());
        assertEquals("another message", exception.getMessage());
        assertNull(exception.getCause());
    }
}
