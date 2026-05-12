package com.devtools.flakeid.test;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class FlakeIdControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testGenerateSingleSuccess() throws Exception {
        String requestBody = """
                {
                    "workerId": 1,
                    "count": 1
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/flakeid/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.ids").isArray())
                .andExpect(jsonPath("$.data.ids.length()").value(1))
                .andExpect(jsonPath("$.data.workerId").value(1))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        String id = json.get("data").get("ids").get(0).asText();
        assertTrue(id.length() >= 15 && id.length() <= 19);
    }

    @Test
    void testGenerateBatchSuccess() throws Exception {
        int batchSize = 5;
        String requestBody = """
                {
                    "workerId": 100,
                    "count": %d
                }
                """.formatted(batchSize);

        MvcResult result = mockMvc.perform(post("/api/flakeid/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.ids.length()").value(batchSize))
                .andExpect(jsonPath("$.data.count").value(batchSize))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        JsonNode ids = json.get("data").get("ids");
        assertEquals(batchSize, ids.size());
    }

    @Test
    void testParseSuccess() throws Exception {
        String generateBody = """
                {
                    "workerId": 42,
                    "count": 1
                }
                """;

        MvcResult genResult = mockMvc.perform(post("/api/flakeid/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(generateBody))
                .andReturn();

        JsonNode genJson = objectMapper.readTree(genResult.getResponse().getContentAsString());
        String id = genJson.get("data").get("ids").get(0).asText();

        String parseBody = """
                {
                    "id": "%s"
                }
                """.formatted(id);

        mockMvc.perform(post("/api/flakeid/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(parseBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.originalId").value(id))
                .andExpect(jsonPath("$.data.workerId").value(42));
    }

    @Test
    void testErrorWorkerIdOutOfBounds() throws Exception {
        String requestBody = """
                {
                    "workerId": 2000,
                    "count": 1
                }
                """;

        mockMvc.perform(post("/api/flakeid/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_WORKER_ID"));
    }

    @Test
    void testErrorBatchSizeExceedMax() throws Exception {
        String requestBody = """
                {
                    "workerId": 1,
                    "count": 2000
                }
                """;

        mockMvc.perform(post("/api/flakeid/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_BATCH_SIZE"));
    }

    @Test
    void testErrorInvalidIdParse() throws Exception {
        String requestBody = """
                {
                    "id": "invalid-id-123"
                }
                """;

        mockMvc.perform(post("/api/flakeid/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_ID"));
    }

    @Test
    void testErrorNegativeWorkerId() throws Exception {
        String requestBody = """
                {
                    "workerId": -1,
                    "count": 1
                }
                """;

        mockMvc.perform(post("/api/flakeid/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_WORKER_ID"));
    }

    @Test
    void testErrorZeroBatchSize() throws Exception {
        String requestBody = """
                {
                    "workerId": 1,
                    "count": 0
                }
                """;

        mockMvc.perform(post("/api/flakeid/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_BATCH_SIZE"));
    }

    @Test
    void testResponseStructureSuccess() throws Exception {
        String requestBody = """
                {
                    "workerId": 1
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/flakeid/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());

        assertTrue(json.has("success"));
        assertTrue(json.has("data"));
        assertTrue(json.get("success").asBoolean());

        JsonNode data = json.get("data");
        assertTrue(data.has("ids"));
        assertTrue(data.has("workerId"));
        assertTrue(data.has("count"));
        assertTrue(data.has("epoch"));
        assertTrue(data.has("timestampBits"));
        assertTrue(data.has("workerIdBits"));
        assertTrue(data.has("sequenceBits"));
        assertTrue(data.has("maxSequencePerMs"));
    }

    @Test
    void testResponseStructureError() throws Exception {
        String requestBody = """
                {
                    "workerId": 9999
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/flakeid/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());

        assertTrue(json.has("success"));
        assertTrue(json.has("errorCode"));
        assertTrue(json.has("errorMessage"));
        assertFalse(json.get("success").asBoolean());
        assertNotNull(json.get("errorCode").asText());
    }

    @Test
    void testGenerateWithDefaults() throws Exception {
        String requestBody = """
                {
                }
                """;

        mockMvc.perform(post("/api/flakeid/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.workerId").value(0))
                .andExpect(jsonPath("$.data.count").value(1));
    }
}
