package com.devtools.tiercache.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.devtools.tiercache.TierCacheApiConfigRequest;
import com.devtools.tiercache.TierCacheApiGetRequest;
import com.devtools.tiercache.TierCacheApiLevelConfig;
import com.devtools.tiercache.TierCacheApiPutRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.UUID;

@SpringBootTest
@AutoConfigureMockMvc
class TierCacheControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String uniqueNs(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    @Test
    void testConfigPutGetSuccess() throws Exception {
        String ns = uniqueNs("http-success");

        TierCacheApiConfigRequest configRequest = new TierCacheApiConfigRequest(
                ns,
                "COUNT",
                List.of(new TierCacheApiLevelConfig(60000, 10))
        );
        String configJson = objectMapper.writeValueAsString(configRequest);

        mockMvc.perform(post("/api/tiercache/config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(configJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        TierCacheApiPutRequest putRequest = new TierCacheApiPutRequest(ns, "mykey", "myvalue");
        String putJson = objectMapper.writeValueAsString(putRequest);

        mockMvc.perform(post("/api/tiercache/put")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(putJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.success").value(true))
                .andExpect(jsonPath("$.data.evictedEntries").value(0));

        TierCacheApiGetRequest getRequest = new TierCacheApiGetRequest(ns, "mykey");
        String getJson = objectMapper.writeValueAsString(getRequest);

        mockMvc.perform(post("/api/tiercache/get")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(getJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.hit").value(true))
                .andExpect(jsonPath("$.data.hitLevel").value(0))
                .andExpect(jsonPath("$.data.value").value("myvalue"));
    }

    @Test
    void testGetMiss() throws Exception {
        String ns = uniqueNs("http-miss");

        TierCacheApiConfigRequest configRequest = new TierCacheApiConfigRequest(
                ns,
                "COUNT",
                List.of(new TierCacheApiLevelConfig(60000, 10))
        );
        String configJson = objectMapper.writeValueAsString(configRequest);

        mockMvc.perform(post("/api/tiercache/config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(configJson))
                .andExpect(status().isOk());

        TierCacheApiGetRequest getRequest = new TierCacheApiGetRequest(ns, "nonexistent");
        String getJson = objectMapper.writeValueAsString(getRequest);

        mockMvc.perform(post("/api/tiercache/get")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(getJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.hit").value(false))
                .andExpect(jsonPath("$.data.value").doesNotExist());
    }

    @Test
    void testErrorNamespaceNotFound() throws Exception {
        TierCacheApiPutRequest putRequest = new TierCacheApiPutRequest("unknown-ns", "k", "v");
        String putJson = objectMapper.writeValueAsString(putRequest);

        mockMvc.perform(post("/api/tiercache/put")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(putJson))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NAMESPACE_NOT_FOUND"))
                .andExpect(jsonPath("$.errorMessage").exists());
    }

    @Test
    void testErrorInvalidCapacityPolicy() throws Exception {
        TierCacheApiConfigRequest configRequest = new TierCacheApiConfigRequest(
                "invalid-policy",
                "INVALID",
                List.of(new TierCacheApiLevelConfig(60000, 10))
        );
        String configJson = objectMapper.writeValueAsString(configRequest);

        mockMvc.perform(post("/api/tiercache/config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(configJson))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_PARAMETER"));
    }

    @Test
    void testErrorNullRequiredFields() throws Exception {
        TierCacheApiConfigRequest configRequest = new TierCacheApiConfigRequest(
                null,
                "COUNT",
                List.of(new TierCacheApiLevelConfig(60000, 10))
        );
        String configJson = objectMapper.writeValueAsString(configRequest);

        mockMvc.perform(post("/api/tiercache/config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(configJson))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testErrorTooManyLevels() throws Exception {
        TierCacheApiConfigRequest configRequest = new TierCacheApiConfigRequest(
                "toomany",
                "COUNT",
                List.of(
                        new TierCacheApiLevelConfig(60000, 1),
                        new TierCacheApiLevelConfig(60000, 1),
                        new TierCacheApiLevelConfig(60000, 1),
                        new TierCacheApiLevelConfig(60000, 1),
                        new TierCacheApiLevelConfig(60000, 1),
                        new TierCacheApiLevelConfig(60000, 1)
                )
        );
        String configJson = objectMapper.writeValueAsString(configRequest);

        mockMvc.perform(post("/api/tiercache/config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(configJson))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_LEVELS"));
    }

    @Test
    void testGetStatsEndpoint() throws Exception {
        String ns = uniqueNs("http-stats");

        TierCacheApiConfigRequest configRequest = new TierCacheApiConfigRequest(
                ns,
                "COUNT",
                List.of(new TierCacheApiLevelConfig(60000, 5))
        );
        String configJson = objectMapper.writeValueAsString(configRequest);

        mockMvc.perform(post("/api/tiercache/config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(configJson))
                .andExpect(status().isOk());

        TierCacheApiPutRequest putRequest = new TierCacheApiPutRequest(ns, "k1", "v1");
        mockMvc.perform(post("/api/tiercache/put")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(putRequest)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/tiercache/stats/" + ns))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.namespace").value(ns))
                .andExpect(jsonPath("$.data.totalEntries").value(1))
                .andExpect(jsonPath("$.data.capacityPolicy").value("COUNT"));
    }
}
