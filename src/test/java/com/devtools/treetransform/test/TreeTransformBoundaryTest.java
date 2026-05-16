package com.devtools.treetransform.test;

import static org.junit.jupiter.api.Assertions.*;

import com.devtools.treetransform.TreeTransformException;
import com.devtools.treetransform.TreeTransformService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

class TreeTransformBoundaryTest {

    private TreeTransformService service;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        service = new TreeTransformService();
        objectMapper = new ObjectMapper();
    }

    @Test
    void testCycleDetection() throws Exception {
        ObjectNode root = objectMapper.createObjectNode();
        ObjectNode level1 = objectMapper.createObjectNode();
        ObjectNode level2 = objectMapper.createObjectNode();

        root.set("a", level1);
        level1.set("b", level2);
        level2.set("c", root);

        TreeTransformService.FlattenRequest request =
                new TreeTransformService.FlattenRequest(root, false);

        TreeTransformException exception = assertThrows(
                TreeTransformException.class,
                () -> service.flatten(request)
        );

        assertEquals("CYCLE_DETECTED", exception.getErrorCode());
        assertNotNull(exception.getCycleWitness());
        assertTrue(exception.getCycleWitness().path().size() > 0);
        assertTrue(exception.getCycleWitness().path().contains("..."));
    }

    @Test
    void testNodeCountExceeded() throws Exception {
        ObjectNode root = objectMapper.createObjectNode();
        ArrayNode array = root.putArray("items");

        for (int i = 0; i < 10001; i++) {
            array.add(i);
        }

        TreeTransformService.FlattenRequest request =
                new TreeTransformService.FlattenRequest(root, false);

        TreeTransformException exception = assertThrows(
                TreeTransformException.class,
                () -> service.flatten(request)
        );

        assertEquals("NODES_EXCEEDED", exception.getErrorCode());
    }

    @Test
    void testLargeNodeCountWithinLimit() throws Exception {
        ObjectNode root = objectMapper.createObjectNode();
        ArrayNode array = root.putArray("items");

        for (int i = 0; i < 1000; i++) {
            array.add(i);
        }

        TreeTransformService.FlattenRequest request =
                new TreeTransformService.FlattenRequest(root, false);

        TreeTransformService.FlatTreeResult result = service.flatten(request);

        assertNotNull(result);
        assertEquals(1002, result.totalNodes());
    }

    @Test
    void testSparseArrayRestore() {
        Map<String, String> flatMap = new LinkedHashMap<>();
        flatMap.put("[0]", "first");
        flatMap.put("[2]", "third");
        flatMap.put("[5]", "sixth");

        TreeTransformService.RestoreRequest request =
                new TreeTransformService.RestoreRequest(flatMap, true);

        TreeTransformService.RestoreResult result = service.restore(request);

        assertNotNull(result);
        assertTrue(result.tree().isArray());
        assertEquals(6, result.tree().size());
        assertEquals("first", result.tree().get(0).asText());
        assertTrue(result.tree().get(1).isNull());
        assertEquals("third", result.tree().get(2).asText());
        assertTrue(result.tree().get(3).isNull());
        assertTrue(result.tree().get(4).isNull());
        assertEquals("sixth", result.tree().get(5).asText());
    }

    @Test
    void testNestedArrayRestore() {
        Map<String, String> flatMap = new LinkedHashMap<>();
        flatMap.put("[0].[0]", "a");
        flatMap.put("[0].[1]", "b");
        flatMap.put("[1].[0]", "c");

        TreeTransformService.RestoreRequest request =
                new TreeTransformService.RestoreRequest(flatMap, true);

        TreeTransformService.RestoreResult result = service.restore(request);

        assertNotNull(result);
        assertTrue(result.tree().isArray());
        assertEquals(2, result.tree().size());
        assertEquals("a", result.tree().get(0).get(0).asText());
        assertEquals("b", result.tree().get(0).get(1).asText());
        assertEquals("c", result.tree().get(1).get(0).asText());
    }

    @Test
    void testNullValueHandling() throws Exception {
        String json = "{\"a\": null, \"b\": {\"c\": null}}";
        ObjectNode root = (ObjectNode) objectMapper.readTree(json);

        TreeTransformService.FlattenRequest request =
                new TreeTransformService.FlattenRequest(root, false);
        TreeTransformService.FlatTreeResult result = service.flatten(request);

        assertNotNull(result);
        assertTrue(result.flatMap().containsKey("a"));
        assertTrue(result.flatMap().containsKey("b.c"));
        assertEquals("null", result.flatMap().get("a"));
        assertEquals("null", result.flatMap().get("b.c"));

        TreeTransformService.RestoreRequest restoreRequest =
                new TreeTransformService.RestoreRequest(result.flatMap(), true);
        TreeTransformService.RestoreResult restoreResult = service.restore(restoreRequest);

        assertNotNull(restoreResult);
        assertTrue(restoreResult.tree().get("a").isNull());
        assertTrue(restoreResult.tree().get("b").get("c").isNull());
    }

    @Test
    void testTypeConflictDetection() {
        Map<String, String> flatMap = new LinkedHashMap<>();
        flatMap.put("a.[0]", "arrayValue");
        flatMap.put("a.key", "objectValue");

        TreeTransformService.RestoreRequest request =
                new TreeTransformService.RestoreRequest(flatMap, true);

        TreeTransformException exception = assertThrows(
                TreeTransformException.class,
                () -> service.restore(request)
        );

        assertEquals("PATH_CONFLICT", exception.getErrorCode());
        assertNotNull(exception.getConflicts());
        assertTrue(exception.getConflicts().size() > 0);
    }

    @Test
    void testComplexObjectArrayMix() throws Exception {
        String json = "{" +
                "\"users\": [" +
                "  {\"name\": \"Alice\", \"age\": 30}," +
                "  {\"name\": \"Bob\", \"age\": 25}" +
                "]" +
                "}";
        ObjectNode root = (ObjectNode) objectMapper.readTree(json);

        TreeTransformService.FlattenRequest request =
                new TreeTransformService.FlattenRequest(root, false);
        TreeTransformService.FlatTreeResult result = service.flatten(request);

        assertNotNull(result);
        assertTrue(result.flatMap().containsKey("users.[0].name"));
        assertTrue(result.flatMap().containsKey("users.[0].age"));
        assertTrue(result.flatMap().containsKey("users.[1].name"));
        assertTrue(result.flatMap().containsKey("users.[1].age"));

        assertEquals("Alice", result.flatMap().get("users.[0].name"));
        assertEquals("30", result.flatMap().get("users.[0].age"));
    }

    @Test
    void testMetadataStripping() throws Exception {
        String json = "{\"a\": 1, \"b\": \"test\"}";
        ObjectNode root = (ObjectNode) objectMapper.readTree(json);

        TreeTransformService.FlattenRequest requestWithMetadata =
                new TreeTransformService.FlattenRequest(root, true);
        TreeTransformService.FlatTreeResult resultWith = service.flatten(requestWithMetadata);

        assertNotNull(resultWith.metadata());

        Map<String, String> flatMap = resultWith.flatMap();
        TreeTransformService.RestoreRequest restoreRequest =
                new TreeTransformService.RestoreRequest(flatMap, true);
        TreeTransformService.RestoreResult restoreResult = service.restore(restoreRequest);

        assertNotNull(restoreResult);
        assertEquals(3, restoreResult.restoredNodes());
    }

    @Test
    void testAllPrimitiveTypes() throws Exception {
        String json = "{" +
                "\"string\": \"hello\"," +
                "\"number\": 123," +
                "\"boolean\": true," +
                "\"nullValue\": null" +
                "}";
        ObjectNode root = (ObjectNode) objectMapper.readTree(json);

        TreeTransformService.FlattenRequest request =
                new TreeTransformService.FlattenRequest(root, false);
        TreeTransformService.FlatTreeResult result = service.flatten(request);

        TreeTransformService.RestoreRequest restoreRequest =
                new TreeTransformService.RestoreRequest(result.flatMap(), true);
        TreeTransformService.RestoreResult restoreResult = service.restore(restoreRequest);

        assertNotNull(restoreResult);
        assertEquals("hello", restoreResult.tree().get("string").asText());
        assertEquals(123, restoreResult.tree().get("number").asInt());
        assertTrue(restoreResult.tree().get("boolean").asBoolean());
        assertTrue(restoreResult.tree().get("nullValue").isNull());
    }
}
