package com.devtools.optlock.test;

import com.devtools.optlock.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class OptLockControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OptLockService optLockService;

    @AfterEach
    void tearDown() {
        optLockService.getVersionTable().clear();
    }

    @Test
    void testSingleSuccessSubmit() throws Exception {
        VersionTable versionTable = optLockService.getVersionTable();
        String key = "http-entity-001";
        versionTable.set(key, 1);

        OptLockApiRequest request = new OptLockApiRequest(List.of(
                new OptLockApiRequest.OptLockApiItem(
                        key,
                        1,
                        2,
                        null
                )
        ));
        String jsonRequest = objectMapper.writeValueAsString(request);

        MvcResult result = mockMvc.perform(post("/api/optlock/batch-submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allSuccess").value(true))
                .andExpect(jsonPath("$.data.totalCount").value(1))
                .andExpect(jsonPath("$.data.successCount").value(1))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        JsonNode items = json.path("data").path("items");
        assertEquals(1, items.size());
        
        JsonNode item = items.get(0);
        assertTrue(item.path("success").asBoolean());
        assertEquals(1, item.path("currentVersion").asInt());
        assertEquals(1, item.path("expectVersion").asInt());
        assertEquals(2, item.path("committedVersion").asInt());
        
        assertEquals(2, versionTable.getCurrentVersion(key).orElse(null));
    }

    @Test
    void testVersionConflict() throws Exception {
        VersionTable versionTable = optLockService.getVersionTable();
        String key = "http-conflict-001";
        versionTable.set(key, 5);

        OptLockApiRequest request = new OptLockApiRequest(List.of(
                new OptLockApiRequest.OptLockApiItem(
                        key,
                        1,
                        2,
                        null
                )
        ));
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/optlock/batch-submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allSuccess").value(false))
                .andExpect(jsonPath("$.data.conflictCount").value(1))
                .andExpect(jsonPath("$.data.items[0].success").value(false))
                .andExpect(jsonPath("$.data.items[0].errorCode").value("VERSION_CONFLICT"))
                .andReturn();

        assertEquals(5, versionTable.getCurrentVersion(key).orElse(null));
    }

    @Test
    void testBatchPartialSuccess() throws Exception {
        VersionTable versionTable = optLockService.getVersionTable();
        String key1 = "http-partial-001";
        String key2 = "http-partial-002";
        String key3 = "http-partial-003";
        versionTable.set(key1, 1);
        versionTable.set(key2, 100);

        OptLockApiRequest request = new OptLockApiRequest(List.of(
                new OptLockApiRequest.OptLockApiItem(key1, 1, 2, null),
                new OptLockApiRequest.OptLockApiItem(key2, 1, 2, null),
                new OptLockApiRequest.OptLockApiItem(key3, 1, 2, null)
        ));
        String jsonRequest = objectMapper.writeValueAsString(request);

        MvcResult result = mockMvc.perform(post("/api/optlock/batch-submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allSuccess").value(false))
                .andExpect(jsonPath("$.data.totalCount").value(3))
                .andExpect(jsonPath("$.data.successCount").value(1))
                .andExpect(jsonPath("$.data.conflictCount").value(1))
                .andExpect(jsonPath("$.data.errorCount").value(1))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        JsonNode items = json.path("data").path("items");
        
        assertTrue(items.get(0).path("success").asBoolean());
        assertFalse(items.get(1).path("success").asBoolean());
        assertEquals("VERSION_CONFLICT", items.get(1).path("errorCode").asText());
        assertFalse(items.get(2).path("success").asBoolean());
        assertEquals("MISSING_VERSION", items.get(2).path("errorCode").asText());
        
        assertEquals(2, versionTable.getCurrentVersion(key1).orElse(null));
        assertEquals(100, versionTable.getCurrentVersion(key2).orElse(null));
    }

    @Test
    void testNullRequestBody() throws Exception {
        mockMvc.perform(post("/api/optlock/batch-submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(""))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void testNullItems() throws Exception {
        OptLockApiRequest request = new OptLockApiRequest(null);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/optlock/batch-submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testEmptyItems() throws Exception {
        OptLockApiRequest request = new OptLockApiRequest(List.of());
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/optlock/batch-submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testBatchSizeExceeded() throws Exception {
        List<OptLockApiRequest.OptLockApiItem> items = new java.util.ArrayList<>();
        for (int i = 0; i < VersionPathConfig.getDefaultMaxBatchSize() + 1; i++) {
            items.add(new OptLockApiRequest.OptLockApiItem("k-" + i, 1, 2, null));
        }
        OptLockApiRequest request = new OptLockApiRequest(items);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/optlock/batch-submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("BATCH_SIZE_EXCEEDED"));
    }

    @Test
    void testDuplicateKey() throws Exception {
        OptLockApiRequest request = new OptLockApiRequest(List.of(
                new OptLockApiRequest.OptLockApiItem("dup-http", 1, 2, null),
                new OptLockApiRequest.OptLockApiItem("dup-http", 1, 2, null)
        ));
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/optlock/batch-submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("KEY_DUPLICATE"));
    }

    @Test
    void testStringVersionSuccess() throws Exception {
        VersionTable versionTable = optLockService.getVersionTable();
        String key = "http-str-001";
        versionTable.set(key, "v1");

        OptLockApiRequest request = new OptLockApiRequest(List.of(
                new OptLockApiRequest.OptLockApiItem(key, "v1", "v2", null)
        ));
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/optlock/batch-submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allSuccess").value(true))
                .andReturn();

        assertEquals("v2", versionTable.getCurrentVersion(key).orElse(null));
    }

    @Test
    void testWithEntityPayload() throws Exception {
        VersionTable versionTable = optLockService.getVersionTable();
        String key = "http-payload-001";
        versionTable.set(key, 3);

        Map<String, Object> payload = Map.of(
                "id", key,
                "name", "Test Entity",
                "version", 3
        );

        OptLockApiRequest request = new OptLockApiRequest(List.of(
                new OptLockApiRequest.OptLockApiItem(key, 3, 4, payload)
        ));
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/optlock/batch-submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allSuccess").value(true))
                .andReturn();

        assertEquals(4, versionTable.getCurrentVersion(key).orElse(null));
    }

    @Test
    void testAllConflictBatch() throws Exception {
        VersionTable versionTable = optLockService.getVersionTable();
        String key1 = "http-all-conflict-1";
        String key2 = "http-all-conflict-2";
        versionTable.set(key1, 10);
        versionTable.set(key2, 20);

        OptLockApiRequest request = new OptLockApiRequest(List.of(
                new OptLockApiRequest.OptLockApiItem(key1, 1, 2, null),
                new OptLockApiRequest.OptLockApiItem(key2, 2, 3, null)
        ));
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/optlock/batch-submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allSuccess").value(false))
                .andExpect(jsonPath("$.data.successCount").value(0))
                .andExpect(jsonPath("$.data.conflictCount").value(2))
                .andReturn();

        assertEquals(10, versionTable.getCurrentVersion(key1).orElse(null));
        assertEquals(20, versionTable.getCurrentVersion(key2).orElse(null));
    }
}
