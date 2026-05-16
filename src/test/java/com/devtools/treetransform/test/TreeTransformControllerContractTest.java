package com.devtools.treetransform.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.devtools.treetransform.api.TreeTransformController;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

@SpringBootTest
@AutoConfigureMockMvc
class TreeTransformControllerContractTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testFlattenSuccess() throws Exception {
        String jsonTree = "{" +
                "\"name\": \"test\"," +
                "\"value\": 123," +
                "\"nested\": {\"key\": \"value\"}" +
                "}";
        JsonNode tree = objectMapper.readTree(jsonTree);

        TreeTransformController.FlattenApiRequest request =
                new TreeTransformController.FlattenApiRequest(tree, false);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/treetransform/flatten")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.flatMap['name']").value("test"))
                .andExpect(jsonPath("$.data.flatMap['value']").value(123))
                .andExpect(jsonPath("$.data.flatMap['nested.key']").value("value"))
                .andExpect(jsonPath("$.data.escapeVersion").value(1));
    }

    @Test
    void testRestoreSuccess() throws Exception {
        Map<String, String> flatMap = new LinkedHashMap<>();
        flatMap.put("name", "test");
        flatMap.put("value", "123");
        flatMap.put("nested.key", "value");

        TreeTransformController.RestoreApiRequest request =
                new TreeTransformController.RestoreApiRequest(flatMap, true);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/treetransform/restore")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.tree.name").value("test"))
                .andExpect(jsonPath("$.data.tree.value").value(123))
                .andExpect(jsonPath("$.data.tree.nested.key").value("value"));
    }

    @Test
    void testRoundTrip() throws Exception {
        String originalJson = "{" +
                "\"a\": 1," +
                "\"b\": {\"c\": 2}," +
                "\"d\": [1, 2, 3]" +
                "}";
        JsonNode originalTree = objectMapper.readTree(originalJson);

        TreeTransformController.FlattenApiRequest flattenRequest =
                new TreeTransformController.FlattenApiRequest(originalTree, false);
        String flattenRequestJson = objectMapper.writeValueAsString(flattenRequest);

        String flattenResponse = mockMvc.perform(post("/api/treetransform/flatten")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(flattenRequestJson))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        JsonNode flattenResult = objectMapper.readTree(flattenResponse);
        JsonNode flatMapNode = flattenResult.get("data").get("flatMap");
        Map<String, String> flatMap = objectMapper.convertValue(
                flatMapNode,
                new com.fasterxml.jackson.core.type.TypeReference<Map<String, String>>() {}
        );

        TreeTransformController.RestoreApiRequest restoreRequest =
                new TreeTransformController.RestoreApiRequest(flatMap, true);
        String restoreRequestJson = objectMapper.writeValueAsString(restoreRequest);

        mockMvc.perform(post("/api/treetransform/restore")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(restoreRequestJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.tree.a").value(1))
                .andExpect(jsonPath("$.data.tree.b.c").value(2))
                .andExpect(jsonPath("$.data.tree.d[0]").value(1))
                .andExpect(jsonPath("$.data.tree.d[1]").value(2))
                .andExpect(jsonPath("$.data.tree.d[2]").value(3));
    }

    @Test
    void testPathConflictError() throws Exception {
        Map<String, String> flatMap = new LinkedHashMap<>();
        flatMap.put("a", "value1");
        flatMap.put("a.b", "value2");

        TreeTransformController.RestoreApiRequest request =
                new TreeTransformController.RestoreApiRequest(flatMap, true);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/treetransform/restore")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("PATH_CONFLICT"))
                .andExpect(jsonPath("$.errorDetails.conflicts").isArray())
                .andExpect(jsonPath("$.errorDetails.conflicts.length()").value(1));
    }

    @Test
    void testNullInputError() throws Exception {
        TreeTransformController.FlattenApiRequest request =
                new TreeTransformController.FlattenApiRequest(null, false);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/treetransform/flatten")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("EMPTY_TREE"));
    }

    @Test
    void testGetConfig() throws Exception {
        mockMvc.perform(get("/api/treetransform/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.maxDepth").value(100))
                .andExpect(jsonPath("$.data.maxNodes").value(10000))
                .andExpect(jsonPath("$.data.pathSeparator").value("."))
                .andExpect(jsonPath("$.data.escapeTableVersion").value(1));
    }

    @Test
    void testValidateSuccess() throws Exception {
        Map<String, String> flatMap = new HashMap<>();
        flatMap.put("a.b.c", "value");
        flatMap.put("x.[0]", "array");

        TreeTransformController.ValidationApiRequest request =
                new TreeTransformController.ValidationApiRequest(flatMap, null, null);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/treetransform/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.valid").value(true));
    }

    @Test
    void testFlattenWithMetadata() throws Exception {
        String jsonTree = "{\"name\": \"test\", \"value\": 123}";
        JsonNode tree = objectMapper.readTree(jsonTree);

        TreeTransformController.FlattenApiRequest request =
                new TreeTransformController.FlattenApiRequest(tree, true);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/treetransform/flatten")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.metadata").isMap())
                .andExpect(jsonPath("$.data.metadata['name'].nodeType").value("string"))
                .andExpect(jsonPath("$.data.metadata['value'].nodeType").value("number"));
    }

    @Test
    void testFlattenArray() throws Exception {
        String jsonTree = "{\"items\": [\"a\", \"b\", \"c\"]}";
        JsonNode tree = objectMapper.readTree(jsonTree);

        TreeTransformController.FlattenApiRequest request =
                new TreeTransformController.FlattenApiRequest(tree, false);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/treetransform/flatten")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.flatMap['items.[0]']").value("a"))
                .andExpect(jsonPath("$.data.flatMap['items.[1]']").value("b"))
                .andExpect(jsonPath("$.data.flatMap['items.[2]']").value("c"));
    }
}
