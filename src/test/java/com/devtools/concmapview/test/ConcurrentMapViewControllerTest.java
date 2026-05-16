package com.devtools.concmapview.test;

import com.devtools.concmapview.ConcurrentMapViewController;
import com.devtools.concmapview.ConcurrentMapViewService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.HashMap;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

public class ConcurrentMapViewControllerTest {
    private MockMvc mockMvc;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        ConcurrentMapViewService service = new ConcurrentMapViewService();
        ConcurrentMapViewController controller = new ConcurrentMapViewController(service);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
        objectMapper = new ObjectMapper();
    }

    @Test
    void testExportViewEndpoint() throws Exception {
        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("strategy", "READ_ONLY_SAFE_VIEW");
        Map<String, String> sourceMap = new HashMap<>();
        sourceMap.put("key1", "value1");
        requestBody.put("sourceMap", sourceMap);

        mockMvc.perform(post("/api/concmapview/export")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void testExportViewWithInvalidStrategy() throws Exception {
        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("strategy", "INVALID");
        requestBody.put("sourceMap", new HashMap<>());

        mockMvc.perform(post("/api/concmapview/export")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestBody)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_STRATEGY"));
    }

    @Test
    void testExportViewWithNullStrategy() throws Exception {
        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("sourceMap", new HashMap<>());

        mockMvc.perform(post("/api/concmapview/export")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestBody)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testConfigEndpoint() throws Exception {
        mockMvc.perform(get("/api/concmapview/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.fingerprintAlgorithm").value("SHA-256"));
    }

    @Test
    void testExportViewWithMasking() throws Exception {
        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("strategy", "VERSIONED_SNAPSHOT");
        Map<String, String> sourceMap = new HashMap<>();
        sourceMap.put("public", "publicData");
        sourceMap.put("private", "secretData");
        requestBody.put("sourceMap", sourceMap);
        requestBody.put("maskedFields", new String[]{"private"});
        requestBody.put("maskType", "DEFAULT");

        mockMvc.perform(post("/api/concmapview/export")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void testExportViewWithMaxEntries() throws Exception {
        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("strategy", "LAZY_DEFENSIVE_COPY");
        Map<String, String> sourceMap = new HashMap<>();
        for (int i = 0; i < 10; i++) {
            sourceMap.put("key" + i, "value" + i);
        }
        requestBody.put("sourceMap", sourceMap);
        requestBody.put("maxEntries", 5);

        mockMvc.perform(post("/api/concmapview/export")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void testUpdateSharedMap() throws Exception {
        mockMvc.perform(post("/api/concmapview/shared/testKey")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("testValue"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void testClearSharedMap() throws Exception {
        mockMvc.perform(delete("/api/concmapview/shared"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void testAllThreeStrategies() throws Exception {
        String[] strategies = {"READ_ONLY_SAFE_VIEW", "LAZY_DEFENSIVE_COPY", "VERSIONED_SNAPSHOT"};

        for (String strategy : strategies) {
            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("strategy", strategy);
            Map<String, String> sourceMap = new HashMap<>();
            sourceMap.put("key", "value");
            requestBody.put("sourceMap", sourceMap);

            mockMvc.perform(post("/api/concmapview/export")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(requestBody)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.strategy").value(strategy));
        }
    }
}
