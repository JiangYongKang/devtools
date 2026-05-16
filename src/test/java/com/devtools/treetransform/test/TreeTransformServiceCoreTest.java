package com.devtools.treetransform.test;

import static org.junit.jupiter.api.Assertions.*;

import com.devtools.treetransform.TreeTransformException;
import com.devtools.treetransform.TreeTransformService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

class TreeTransformServiceCoreTest {

    private TreeTransformService service;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        service = new TreeTransformService();
        objectMapper = new ObjectMapper();
    }

    @Test
    void testFlattenAndRestoreRoundTrip() throws Exception {
        String json = "{" +
                "\"name\": \"test\"," +
                "\"value\": 123," +
                "\"nested\": {\"key\": \"value\"}," +
                "\"array\": [1, 2, 3]" +
                "}";
        JsonNode originalTree = objectMapper.readTree(json);

        TreeTransformService.FlattenRequest flattenRequest =
                new TreeTransformService.FlattenRequest(originalTree, false);
        TreeTransformService.FlatTreeResult flattenResult = service.flatten(flattenRequest);

        assertNotNull(flattenResult);
        assertTrue(flattenResult.keyValuePairs() > 0);

        TreeTransformService.RestoreRequest restoreRequest =
                new TreeTransformService.RestoreRequest(flattenResult.flatMap(), true);
        TreeTransformService.RestoreResult restoreResult = service.restore(restoreRequest);

        assertNotNull(restoreResult);
        assertNotNull(restoreResult.tree());

        assertEquals(originalTree, restoreResult.tree());
    }

    @Test
    void testFlattenWithSpecialKeys() throws Exception {
        String json = "{" +
                "\"key.with.dots\": \"value1\"," +
                "\"key\\\\with\\\\slashes\": \"value2\"" +
                "}";
        JsonNode tree = objectMapper.readTree(json);

        TreeTransformService.FlattenRequest request =
                new TreeTransformService.FlattenRequest(tree, false);
        TreeTransformService.FlatTreeResult result = service.flatten(request);

        assertNotNull(result);
        assertTrue(result.flatMap().containsKey("key\\.with\\.dots"));
        assertTrue(result.flatMap().containsKey("key\\\\with\\\\slashes"));
    }

    @Test
    void testFlattenWithArray() throws Exception {
        String json = "{\"items\": [\"a\", \"b\", \"c\"]}";
        JsonNode tree = objectMapper.readTree(json);

        TreeTransformService.FlattenRequest request =
                new TreeTransformService.FlattenRequest(tree, false);
        TreeTransformService.FlatTreeResult result = service.flatten(request);

        assertNotNull(result);
        assertTrue(result.flatMap().containsKey("items.[0]"));
        assertTrue(result.flatMap().containsKey("items.[1]"));
        assertTrue(result.flatMap().containsKey("items.[2]"));
    }

    @Test
    void testRestoreWithPathConflict() {
        Map<String, String> flatMap = new LinkedHashMap<>();
        flatMap.put("a", "value1");
        flatMap.put("a.b", "value2");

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
    void testRestoreWithMultipleConflicts() {
        Map<String, String> flatMap = new LinkedHashMap<>();
        flatMap.put("x.y", "1");
        flatMap.put("x.y.z", "2");
        flatMap.put("a.b", "3");
        flatMap.put("a.b.c", "4");

        TreeTransformService.RestoreRequest request =
                new TreeTransformService.RestoreRequest(flatMap, true);

        TreeTransformException exception = assertThrows(
                TreeTransformException.class,
                () -> service.restore(request)
        );

        assertEquals("PATH_CONFLICT", exception.getErrorCode());
        assertNotNull(exception.getConflicts());
        assertTrue(exception.getConflicts().size() >= 2);
    }

    @Test
    void testDepthExceeded() throws Exception {
        ObjectNode root = objectMapper.createObjectNode();
        ObjectNode current = root;
        for (int i = 0; i < 101; i++) {
            ObjectNode next = objectMapper.createObjectNode();
            current.set("nested", next);
            current = next;
        }
        current.put("value", "end");

        TreeTransformService.FlattenRequest request =
                new TreeTransformService.FlattenRequest(root, false);

        TreeTransformException exception = assertThrows(
                TreeTransformException.class,
                () -> service.flatten(request)
        );

        assertEquals("DEPTH_EXCEEDED", exception.getErrorCode());
    }

    @Test
    void testNullInput() {
        TreeTransformService.FlattenRequest request =
                new TreeTransformService.FlattenRequest(null, false);

        TreeTransformException exception = assertThrows(
                TreeTransformException.class,
                () -> service.flatten(request)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testEmptyTree() throws Exception {
        JsonNode nullNode = objectMapper.readTree("null");
        TreeTransformService.FlattenRequest request =
                new TreeTransformService.FlattenRequest(nullNode, false);

        TreeTransformException exception = assertThrows(
                TreeTransformException.class,
                () -> service.flatten(request)
        );

        assertEquals("EMPTY_TREE", exception.getErrorCode());
    }

    @Test
    void testValidateValidPaths() {
        Map<String, String> flatMap = new HashMap<>();
        flatMap.put("a.b.c", "value");
        flatMap.put("x.[0]", "array");
        flatMap.put("key\\.with\\.dots", "escaped");

        TreeTransformService.ValidationRequest request =
                new TreeTransformService.ValidationRequest(flatMap, null, null);
        TreeTransformService.ValidationResult result = service.validate(request);

        assertTrue(result.valid());
        assertTrue(result.errors().isEmpty());
    }

    @Test
    void testFlattenWithMetadata() throws Exception {
        String json = "{\"name\": \"test\", \"value\": 123}";
        JsonNode tree = objectMapper.readTree(json);

        TreeTransformService.FlattenRequest request =
                new TreeTransformService.FlattenRequest(tree, true);
        TreeTransformService.FlatTreeResult result = service.flatten(request);

        assertNotNull(result.metadata());
        assertTrue(result.metadata().size() > 0);
        assertNotNull(result.metadata().get("name"));
        assertEquals("string", result.metadata().get("name").nodeType());
    }

    @Test
    void testFlattenWithoutMetadata() throws Exception {
        String json = "{\"name\": \"test\"}";
        JsonNode tree = objectMapper.readTree(json);

        TreeTransformService.FlattenRequest request =
                new TreeTransformService.FlattenRequest(tree, false);
        TreeTransformService.FlatTreeResult result = service.flatten(request);

        assertNull(result.metadata());
    }

    @Test
    void testSameInputSameOutput() throws Exception {
        String json = "{" +
                "\"z\": 1," +
                "\"a\": 2," +
                "\"m\": 3" +
                "}";
        JsonNode tree1 = objectMapper.readTree(json);
        JsonNode tree2 = objectMapper.readTree(json);

        TreeTransformService.FlattenRequest request1 =
                new TreeTransformService.FlattenRequest(tree1, false);
        TreeTransformService.FlatTreeResult result1 = service.flatten(request1);

        TreeTransformService.FlattenRequest request2 =
                new TreeTransformService.FlattenRequest(tree2, false);
        TreeTransformService.FlatTreeResult result2 = service.flatten(request2);

        assertEquals(result1.flatMap().size(), result2.flatMap().size());
        assertEquals(result1.escapeVersion(), result2.escapeVersion());
    }
}
