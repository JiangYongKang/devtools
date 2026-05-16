package com.devtools.nestedpath.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.devtools.nestedpath.AccessMode;
import com.devtools.nestedpath.NestedPathErrorCodes;
import com.devtools.nestedpath.NestedPathException;
import com.devtools.nestedpath.NestedPathService;
import com.devtools.nestedpath.NestedPathService.BatchOperation;
import com.devtools.nestedpath.NestedPathService.BatchOperationResult;
import com.devtools.nestedpath.PathParser;
import com.devtools.nestedpath.PathSegment;

class NestedPathServiceCoreTest {

    private NestedPathService createService() {
        return new NestedPathService();
    }

    private Map<String, Object> createTestRoot() {
        Map<String, Object> root = new LinkedHashMap<>();
        Map<String, Object> user = new LinkedHashMap<>();
        Map<String, Object> profile = new LinkedHashMap<>();
        Map<String, Object> contact = new LinkedHashMap<>();
        List<Object> addresses = new ArrayList<>();
        Map<String, Object> addr1 = new LinkedHashMap<>();
        addr1.put("city", "Beijing");
        addr1.put("zip", "100000");
        Map<String, Object> addr2 = new LinkedHashMap<>();
        addr2.put("city", "Shanghai");
        addr2.put("zip", "200000");
        addresses.add(addr1);
        addresses.add(addr2);
        contact.put("phone", "13800138000");
        contact.put("addresses", addresses);
        profile.put("age", 30);
        profile.put("contact", contact);
        user.put("name", "Alice");
        user.put("profile", profile);
        root.put("data", user);
        root.put("items", List.of("a", "b", "c"));
        root.put("count", 42);
        return root;
    }

    @Test
    void testReadDeepPathSuccess() {
        NestedPathService service = createService();
        Map<String, Object> root = createTestRoot();

        Object result = service.read(root, "data.profile.contact.addresses[0].city", AccessMode.MUTABLE_COPY, null);
        assertEquals("Beijing", result);

        Object result2 = service.read(root, "data.profile.age", AccessMode.MUTABLE_COPY, null);
        assertEquals(30, result2);

        Object result3 = service.read(root, "items[2]", AccessMode.MUTABLE_COPY, null);
        assertEquals("c", result3);
    }

    @Test
    void testReadPathMissing() {
        NestedPathService service = createService();
        Map<String, Object> root = createTestRoot();

        NestedPathException e = assertThrows(NestedPathException.class,
                () -> service.read(root, "data.profile.nonexistent", AccessMode.MUTABLE_COPY, null));
        assertEquals(NestedPathErrorCodes.PATH_MISSING, e.getErrorCode());
    }

    @Test
    void testReadWithDefaultValue() {
        NestedPathService service = createService();
        Map<String, Object> root = createTestRoot();

        Object result = service.read(root, "data.profile.nonexistent", AccessMode.MUTABLE_COPY, "default");
        assertEquals("default", result);
    }

    @Test
    void testReadTypeMismatch() {
        NestedPathService service = createService();
        Map<String, Object> root = createTestRoot();

        NestedPathException e = assertThrows(NestedPathException.class,
                () -> service.read(root, "count.nested", AccessMode.MUTABLE_COPY, null));
        assertEquals(NestedPathErrorCodes.TYPE_MISMATCH, e.getErrorCode());
        assertEquals("Map", e.getExpected());
    }

    @Test
    void testReadArrayIndexOutOfBounds() {
        NestedPathService service = createService();
        Map<String, Object> root = createTestRoot();

        NestedPathException e = assertThrows(NestedPathException.class,
                () -> service.read(root, "items[10]", AccessMode.MUTABLE_COPY, null));
        assertEquals(NestedPathErrorCodes.ARRAY_INDEX_OUT_OF_BOUNDS, e.getErrorCode());
        assertEquals(3, e.getExpected());
        assertEquals(10, e.getActual());
    }

    @Test
    void testReadNullRoot() {
        NestedPathService service = createService();

        NestedPathException e = assertThrows(NestedPathException.class,
                () -> service.read(null, "data", AccessMode.MUTABLE_COPY, null));
        assertEquals(NestedPathErrorCodes.NULL_ROOT, e.getErrorCode());
    }

    @Test
    void testReadSensitivePathDenied() {
        NestedPathService service = createService();
        Map<String, Object> root = new HashMap<>();
        root.put("user", "sensitive");

        NestedPathException e = assertThrows(NestedPathException.class,
                () -> service.read(root, "user.profile", AccessMode.MUTABLE_COPY, null));
        assertEquals(NestedPathErrorCodes.SENSITIVE_PATH_DENIED, e.getErrorCode());
    }

    @Test
    void testWriteSuccess() {
        NestedPathService service = createService();
        Map<String, Object> root = createTestRoot();

        Object result = service.write(root, "data.profile.age", 35);
        Map<?, ?> resultMap = assertInstanceOf(Map.class, result);
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) resultMap.get("data");
        @SuppressWarnings("unchecked")
        Map<String, Object> profile = (Map<String, Object>) data.get("profile");
        assertEquals(35, profile.get("age"));

        @SuppressWarnings("unchecked")
        Map<String, Object> originalData = (Map<String, Object>) root.get("data");
        @SuppressWarnings("unchecked")
        Map<String, Object> originalProfile = (Map<String, Object>) originalData.get("profile");
        assertEquals(30, originalProfile.get("age"));
    }

    @Test
    void testWriteArrayElement() {
        NestedPathService service = createService();
        Map<String, Object> root = createTestRoot();

        Object result = service.write(root, "items[1]", "modified");
        Map<?, ?> resultMap = assertInstanceOf(Map.class, result);
        @SuppressWarnings("unchecked")
        List<Object> items = (List<Object>) resultMap.get("items");
        assertEquals("modified", items.get(1));
        assertEquals("a", items.get(0));
        assertEquals("c", items.get(2));
    }

    @Test
    void testWriteNullRoot() {
        NestedPathService service = createService();

        NestedPathException e = assertThrows(NestedPathException.class,
                () -> service.write(null, "data", "value"));
        assertEquals(NestedPathErrorCodes.NULL_ROOT, e.getErrorCode());
    }

    @Test
    void testCasWriteSuccess() {
        NestedPathService service = createService();
        Map<String, Object> root = createTestRoot();

        Object result = service.casWrite(root, "data.profile.age", 30, 35);
        Map<?, ?> resultMap = assertInstanceOf(Map.class, result);
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) resultMap.get("data");
        @SuppressWarnings("unchecked")
        Map<String, Object> profile = (Map<String, Object>) data.get("profile");
        assertEquals(35, profile.get("age"));
    }

    @Test
    void testCasWriteExpectationMismatch() {
        NestedPathService service = createService();
        Map<String, Object> root = createTestRoot();

        NestedPathException e = assertThrows(NestedPathException.class,
                () -> service.casWrite(root, "data.profile.age", 99, 35));
        assertEquals(NestedPathErrorCodes.CAS_EXPECTATION_MISMATCH, e.getErrorCode());
        assertEquals(99, e.getExpected());
        assertEquals(30, e.getActual());
    }

    @Test
    void testCasWriteNullRoot() {
        NestedPathService service = createService();

        NestedPathException e = assertThrows(NestedPathException.class,
                () -> service.casWrite(null, "data", "old", "new"));
        assertEquals(NestedPathErrorCodes.NULL_ROOT, e.getErrorCode());
    }

    @Test
    void testCasWriteWithNullExpectedValue() {
        NestedPathService service = createService();
        Map<String, Object> root = new HashMap<>();
        root.put("data", null);

        Object result = service.casWrite(root, "data", null, "newValue");
        Map<?, ?> resultMap = assertInstanceOf(Map.class, result);
        assertEquals("newValue", resultMap.get("data"));
    }

    @Test
    void testBatchOperationCasWriteFactoryMethod() {
        BatchOperation op = BatchOperation.casWrite("data.profile.age", 30, 35);
        assertEquals(NestedPathService.OperationType.CAS_WRITE, op.type());
        assertEquals("data.profile.age", op.path());
        assertEquals(30, op.expectedValue());
        assertEquals(35, op.newValue());
        assertNull(op.defaultValue());
    }

    @Test
    void testCasWriteCompetition() throws InterruptedException {
        NestedPathService service = createService();
        Map<String, Object> root = new HashMap<>();
        root.put("counter", 0);

        int threadCount = 10;
        int attemptsPerThread = 100;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch latch = new CountDownLatch(threadCount);
        AtomicInteger totalSuccess = new AtomicInteger(0);
        AtomicInteger totalFail = new AtomicInteger(0);

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    Map<String, Object> localRoot = new HashMap<>(root);
                    localRoot.put("counter", 0);
                    int localSuccess = 0;
                    int localFail = 0;
                    for (int j = 0; j < attemptsPerThread; j++) {
                        int current = (int) service.read(localRoot, "counter", AccessMode.MUTABLE_COPY, null);
                        try {
                            Object updated = service.casWrite(localRoot, "counter", current, current + 1);
                            localRoot = assertInstanceOf(Map.class, updated);
                            localSuccess++;
                        } catch (NestedPathException e) {
                            if (NestedPathErrorCodes.CAS_EXPECTATION_MISMATCH.equals(e.getErrorCode())) {
                                localFail++;
                            } else {
                                throw e;
                            }
                        }
                    }
                    totalSuccess.addAndGet(localSuccess);
                    totalFail.addAndGet(localFail);
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await();
        executor.shutdown();

        assertEquals(threadCount * attemptsPerThread, totalSuccess.get() + totalFail.get());
    }

    @Test
    void testDeleteSuccess() {
        NestedPathService service = createService();
        Map<String, Object> root = createTestRoot();

        Object result = service.delete(root, "data.profile.age");
        Map<?, ?> resultMap = assertInstanceOf(Map.class, result);
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) resultMap.get("data");
        @SuppressWarnings("unchecked")
        Map<String, Object> profile = (Map<String, Object>) data.get("profile");
        assertFalse(profile.containsKey("age"));

        @SuppressWarnings("unchecked")
        Map<String, Object> originalData = (Map<String, Object>) root.get("data");
        @SuppressWarnings("unchecked")
        Map<String, Object> originalProfile = (Map<String, Object>) originalData.get("profile");
        assertTrue(originalProfile.containsKey("age"));
    }

    @Test
    void testDeleteArrayElement() {
        NestedPathService service = createService();
        Map<String, Object> root = createTestRoot();

        Object result = service.delete(root, "items[1]");
        Map<?, ?> resultMap = assertInstanceOf(Map.class, result);
        @SuppressWarnings("unchecked")
        List<Object> items = (List<Object>) resultMap.get("items");
        assertEquals(2, items.size());
        assertEquals("a", items.get(0));
        assertEquals("c", items.get(1));
    }

    @Test
    void testBatchSuccess() {
        NestedPathService service = createService();
        Map<String, Object> root = createTestRoot();

        List<BatchOperation> operations = new ArrayList<>();
        operations.add(BatchOperation.read("data.profile.age", null));
        operations.add(BatchOperation.read("items[0]", null));
        operations.add(BatchOperation.write("count", 100));

        List<BatchOperationResult> results = service.batchExecute(root, operations, false);
        assertEquals(3, results.size());
        assertTrue(results.get(0).success());
        assertEquals(30, results.get(0).result());
        assertTrue(results.get(1).success());
        assertEquals("a", results.get(1).result());
        assertTrue(results.get(2).success());
    }

    @Test
    void testBatchWithMixedSuccessAndFailure() {
        NestedPathService service = createService();
        Map<String, Object> root = createTestRoot();

        List<BatchOperation> operations = new ArrayList<>();
        operations.add(BatchOperation.read("data.profile.age", null));
        operations.add(BatchOperation.read("nonexistent", null));
        operations.add(BatchOperation.read("count", null));

        List<BatchOperationResult> results = service.batchExecute(root, operations, false);
        assertEquals(3, results.size());
        assertTrue(results.get(0).success());
        assertFalse(results.get(1).success());
        assertEquals(NestedPathErrorCodes.PATH_MISSING, results.get(1).errorCode());
        assertTrue(results.get(2).success());
    }

    @Test
    void testBatchSizeExceeded() {
        NestedPathService service = createService();
        Map<String, Object> root = new HashMap<>();

        List<BatchOperation> operations = new ArrayList<>();
        for (int i = 0; i < 101; i++) {
            operations.add(BatchOperation.read("count", null));
        }

        NestedPathException e = assertThrows(NestedPathException.class,
                () -> service.batchExecute(root, operations, false));
        assertEquals(NestedPathErrorCodes.BATCH_SIZE_EXCEEDED, e.getErrorCode());
    }

    @Test
    void testPathParserQuotedKeys() {
        PathParser parser = new PathParser();

        List<PathSegment> segments = parser.parse("\"a.b\".c");
        assertEquals(2, segments.size());
        PathSegment.Key keySeg0 = assertInstanceOf(PathSegment.Key.class, segments.get(0));
        assertEquals("a.b", keySeg0.name());
        PathSegment.Key keySeg1 = assertInstanceOf(PathSegment.Key.class, segments.get(1));
        assertEquals("c", keySeg1.name());

        List<PathSegment> segments2 = parser.parse("\"a\\\"b\".c");
        PathSegment.Key keySeg2 = assertInstanceOf(PathSegment.Key.class, segments2.get(0));
        assertEquals("a\"b", keySeg2.name());
    }

    @Test
    void testPathParserInvalidSyntax() {
        PathParser parser = new PathParser();

        NestedPathException e1 = assertThrows(NestedPathException.class,
                () -> parser.parse(".invalid"));
        assertEquals(NestedPathErrorCodes.INVALID_PATH_SYNTAX, e1.getErrorCode());

        NestedPathException e2 = assertThrows(NestedPathException.class,
                () -> parser.parse("invalid."));
        assertEquals(NestedPathErrorCodes.INVALID_PATH_SYNTAX, e2.getErrorCode());

        NestedPathException e3 = assertThrows(NestedPathException.class,
                () -> parser.parse("a[b]"));
        assertEquals(NestedPathErrorCodes.INVALID_PATH_SYNTAX, e3.getErrorCode());
    }
}
