package com.devtools.rediscache.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class RedisCacheControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testSetSuccess() throws Exception {
        String requestBody = "{\"key\": \"api:user:100\", \"value\": \"user-data-100\", \"ttlSeconds\": 60}";

        mockMvc.perform(post("/api/rediscache/set")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.key").value("api:user:100"))
                .andExpect(jsonPath("$.data.success").value(true))
                .andExpect(jsonPath("$.data.ttlSeconds").value(60));
    }

    @Test
    void testGetSuccess() throws Exception {
        mockMvc.perform(post("/api/rediscache/set")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\": \"api:user:200\", \"value\": \"user-data-200\"}"));

        String getRequestBody = "{\"key\": \"api:user:200\"}";

        mockMvc.perform(post("/api/rediscache/get")
                .contentType(MediaType.APPLICATION_JSON)
                .content(getRequestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.key").value("api:user:200"))
                .andExpect(jsonPath("$.data.value").value("user-data-200"))
                .andExpect(jsonPath("$.data.exists").value(true));
    }

    @Test
    void testDeleteSuccess() throws Exception {
        mockMvc.perform(post("/api/rediscache/set")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\": \"api:todelete:300\", \"value\": \"todelete\"}"));

        String deleteRequestBody = "{\"key\": \"api:todelete:300\"}";

        mockMvc.perform(post("/api/rediscache/delete")
                .contentType(MediaType.APPLICATION_JSON)
                .content(deleteRequestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.deleted").value(true));
    }

    @Test
    void testSetAndGetFlow() throws Exception {
        mockMvc.perform(post("/api/rediscache/set")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\": \"api:product:500\", \"value\": \"product-info\", \"ttlSeconds\": 120}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(post("/api/rediscache/get")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\": \"api:product:500\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.value").value("product-info"));
    }

    @Test
    void testSetErrorNullKey() throws Exception {
        String requestBody = "{\"value\": \"test-value\"}";

        mockMvc.perform(post("/api/rediscache/set")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"))
                .andExpect(jsonPath("$.errorComponent").value("key"));
    }

    @Test
    void testSetErrorEmptyKey() throws Exception {
        String requestBody = "{\"key\": \"\", \"value\": \"test-value\"}";

        mockMvc.perform(post("/api/rediscache/set")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_KEY"));
    }

    @Test
    void testSetErrorInvalidKeyWithSpace() throws Exception {
        String requestBody = "{\"key\": \"invalid key\", \"value\": \"test-value\"}";

        mockMvc.perform(post("/api/rediscache/set")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_KEY"));
    }

    @Test
    void testGetErrorNullKey() throws Exception {
        String requestBody = "{}";

        mockMvc.perform(post("/api/rediscache/get")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testErrorResponseStructure() throws Exception {
        mockMvc.perform(post("/api/rediscache/set")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\": \"\", \"value\": \"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.errorCode").exists())
                .andExpect(jsonPath("$.errorMessage").exists());
    }

    @Test
    void testSuccessResponseStructure() throws Exception {
        mockMvc.perform(post("/api/rediscache/set")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\": \"api:test:structure\", \"value\": \"structure-test\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").exists())
                .andExpect(jsonPath("$.errorCode").doesNotExist());
    }

    @Test
    void testBatchSetSuccess() throws Exception {
        String requestBody = "{\"entries\": [" +
                "{\"key\": \"api:batch:a\", \"value\": \"value-a\"}, " +
                "{\"key\": \"api:batch:b\", \"value\": \"value-b\"}" +
                "], \"ttlSeconds\": 300}";

        mockMvc.perform(post("/api/rediscache/batch/set")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.success").value(true))
                .andExpect(jsonPath("$.data.ttlSeconds").value(300));
    }

    @Test
    void testBatchGetSuccess() throws Exception {
        mockMvc.perform(post("/api/rediscache/batch/set")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"entries\": [" +
                        "{\"key\": \"api:batchget:a\", \"value\": \"va\"}, " +
                        "{\"key\": \"api:batchget:b\", \"value\": \"vb\"}" +
                        "]}"));

        String getRequestBody = "{\"keys\": [\"api:batchget:a\", \"api:batchget:b\"]}";

        mockMvc.perform(post("/api/rediscache/batch/get")
                .contentType(MediaType.APPLICATION_JSON)
                .content(getRequestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.entries['api:batchget:a']").value("va"))
                .andExpect(jsonPath("$.data.entries['api:batchget:b']").value("vb"));
    }

    @Test
    void testBatchDeleteSuccess() throws Exception {
        mockMvc.perform(post("/api/rediscache/batch/set")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"entries\": [" +
                        "{\"key\": \"api:batchdel:a\", \"value\": \"x\"}, " +
                        "{\"key\": \"api:batchdel:b\", \"value\": \"y\"}" +
                        "]}"));

        String deleteRequestBody = "{\"keys\": [\"api:batchdel:a\", \"api:batchdel:b\"]}";

        mockMvc.perform(post("/api/rediscache/batch/delete")
                .contentType(MediaType.APPLICATION_JSON)
                .content(deleteRequestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void testExistsSuccess() throws Exception {
        mockMvc.perform(post("/api/rediscache/set")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\": \"api:exists:test\", \"value\": \"exists-test\"}"));

        mockMvc.perform(post("/api/rediscache/exists")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\": \"api:exists:test\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.exists").value(true));
    }

    @Test
    void testGetNotExists() throws Exception {
        mockMvc.perform(post("/api/rediscache/get")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\": \"api:nonexistent:key\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.exists").value(false));
    }
}
