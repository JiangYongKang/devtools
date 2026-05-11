package com.devtools.webhookrecv.test;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class WebhookControllerApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testRegisterEndpointApiSuccess() throws Exception {
        String requestBody = """
            {
                "ttlMinutes": 30,
                "maxRecords": 50,
                "secretKey": "my-secret",
                "verifySignature": false
            }
            """;

        MvcResult result = mockMvc.perform(post("/api/webhook/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.endpointId").exists())
                .andExpect(jsonPath("$.callbackUrl").exists())
                .andExpect(jsonPath("$.ttlMinutes").value(30))
                .andExpect(jsonPath("$.maxRecords").value(50))
                .andExpect(jsonPath("$.verifySignature").value(false))
                .andExpect(jsonPath("$.createdAt").exists())
                .andExpect(jsonPath("$.remainingTtlMillis").exists())
                .andReturn();

        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());
        assertNotNull(response.get("endpointId").asText());
        assertFalse(response.get("endpointId").asText().isBlank());
        assertTrue(response.get("callbackUrl").asText().contains("/api/webhook/recv/"));
    }

    @Test
    void testRegisterEndpointApiWithDefaults() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/webhook/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.endpointId").exists())
                .andExpect(jsonPath("$.ttlMinutes").value(60))
                .andExpect(jsonPath("$.maxRecords").value(100))
                .andExpect(jsonPath("$.verifySignature").value(false))
                .andReturn();

        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());
        assertNotNull(response.get("endpointId").asText());
    }

    @Test
    void testRegisterEndpointApiInvalidTtl() throws Exception {
        String requestBody = """
            {
                "ttlMinutes": 0
            }
            """;

        mockMvc.perform(post("/api/webhook/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_TTL"));
    }

    @Test
    void testListEndpointsApi() throws Exception {
        mockMvc.perform(post("/api/webhook/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/webhook/endpoints"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").isNumber())
                .andExpect(jsonPath("$.endpoints").isArray());
    }

    @Test
    void testGetEndpointApiNotFound() throws Exception {
        mockMvc.perform(get("/api/webhook/endpoints/non-existent-id"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("ENDPOINT_NOT_FOUND"));
    }

    @Test
    void testGetEndpointApiSuccess() throws Exception {
        MvcResult registerResult = mockMvc.perform(post("/api/webhook/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode registerResponse = objectMapper.readTree(registerResult.getResponse().getContentAsString());
        String endpointId = registerResponse.get("endpointId").asText();

        mockMvc.perform(get("/api/webhook/endpoints/" + endpointId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.endpointId").value(endpointId))
                .andExpect(jsonPath("$.records").isArray())
                .andExpect(jsonPath("$.recordCount").value(0));
    }

    @Test
    void testDeleteEndpointApiSuccess() throws Exception {
        MvcResult registerResult = mockMvc.perform(post("/api/webhook/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode registerResponse = objectMapper.readTree(registerResult.getResponse().getContentAsString());
        String endpointId = registerResponse.get("endpointId").asText();

        mockMvc.perform(delete("/api/webhook/endpoints/" + endpointId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deleted").value(true));

        mockMvc.perform(get("/api/webhook/endpoints/" + endpointId))
                .andExpect(status().isNotFound());
    }

    @Test
    void testDeleteEndpointApiNotFound() throws Exception {
        mockMvc.perform(delete("/api/webhook/endpoints/non-existent-id"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("ENDPOINT_NOT_FOUND"));
    }

    @Test
    void testReceiveCallbackApiSuccess() throws Exception {
        MvcResult registerResult = mockMvc.perform(post("/api/webhook/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode registerResponse = objectMapper.readTree(registerResult.getResponse().getContentAsString());
        String endpointId = registerResponse.get("endpointId").asText();

        mockMvc.perform(post("/api/webhook/recv/" + endpointId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Custom", "test-value")
                        .content("{\"event\":\"payment.completed\",\"amount\":100}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.received").value(true));

        MvcResult getResult = mockMvc.perform(get("/api/webhook/endpoints/" + endpointId))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode getResponse = objectMapper.readTree(getResult.getResponse().getContentAsString());
        assertEquals(1, getResponse.get("recordCount").asInt());

        JsonNode record = getResponse.get("records").get(0);
        assertEquals(1, record.get("sequence").asInt());
        assertEquals("POST", record.get("method").asText());
        assertTrue(record.get("headers").has("X-Custom"));
        assertTrue(record.get("rawBody").asText().contains("payment.completed"));
    }

    @Test
    void testReceiveCallbackApiEndpointNotFound() throws Exception {
        mockMvc.perform(post("/api/webhook/recv/non-existent-id")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("ENDPOINT_NOT_FOUND"));
    }

    @Test
    void testRegisterReceiveQueryDeleteFlow() throws Exception {
        MvcResult registerResult = mockMvc.perform(post("/api/webhook/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ttlMinutes\":30,\"maxRecords\":10}"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode registerResponse = objectMapper.readTree(registerResult.getResponse().getContentAsString());
        String endpointId = registerResponse.get("endpointId").asText();
        String callbackUrl = registerResponse.get("callbackUrl").asText();

        assertTrue(callbackUrl.contains(endpointId));

        for (int i = 1; i <= 3; i++) {
            mockMvc.perform(post("/api/webhook/recv/" + endpointId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"seq\":" + i + "}"))
                    .andExpect(status().isOk());
        }

        MvcResult getResult = mockMvc.perform(get("/api/webhook/endpoints/" + endpointId))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode getResponse = objectMapper.readTree(getResult.getResponse().getContentAsString());
        assertEquals(3, getResponse.get("recordCount").asInt());
        assertEquals(3, getResponse.get("records").size());

        mockMvc.perform(delete("/api/webhook/endpoints/" + endpointId))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/webhook/endpoints/" + endpointId))
                .andExpect(status().isNotFound());
    }
}
