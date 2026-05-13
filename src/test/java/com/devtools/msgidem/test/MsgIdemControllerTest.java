package com.devtools.msgidem.test;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.devtools.msgidem.api.MsgIdemApiRequest;
import com.devtools.msgidem.api.MsgIdemApiResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class MsgIdemControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testCheckFirstTimeSuccess() throws Exception {
        MsgIdemApiRequest request = new MsgIdemApiRequest(
                "order-http-1",
                "delivery-http-1",
                "{\"data\":\"test\"}",
                Map.of(),
                3600L,
                3
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        MvcResult result = mockMvc.perform(post("/api/msgidem/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.state").value("PROCESSING"))
                .andExpect(jsonPath("$.data.compositeKey").exists())
                .andExpect(jsonPath("$.data.firstSeenAt").exists())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        assertTrue(json.get("data").get("shouldProcess") == null || !json.has("data.shouldProcess"));
    }

    @Test
    void testCheckWithMarkSuccess() throws Exception {
        MsgIdemApiRequest checkRequest = new MsgIdemApiRequest(
                "order-http-2",
                "delivery-http-2",
                "{\"data\":\"test\"}",
                Map.of(),
                3600L,
                3
        );
        String checkJson = objectMapper.writeValueAsString(checkRequest);

        MvcResult checkResult = mockMvc.perform(post("/api/msgidem/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(checkJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("PROCESSING"))
                .andReturn();

        JsonNode checkJsonNode = objectMapper.readTree(checkResult.getResponse().getContentAsString());
        String compositeKey = checkJsonNode.get("data").get("compositeKey").asText();

        MsgIdemApiResponse.MarkSuccessRequest successRequest =
                new MsgIdemApiResponse.MarkSuccessRequest(compositeKey, 3600L, 3);
        String successJson = objectMapper.writeValueAsString(successRequest);

        mockMvc.perform(post("/api/msgidem/mark-success")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(successJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.state").value("SUCCESS"));
    }

    @Test
    void testCheckThenMarkFailureThenExhaustBudget() throws Exception {
        MsgIdemApiRequest checkRequest = new MsgIdemApiRequest(
                "order-http-3",
                "delivery-http-3",
                "{\"data\":\"test\"}",
                Map.of(),
                3600L,
                1
        );
        String checkJson = objectMapper.writeValueAsString(checkRequest);

        MvcResult checkResult = mockMvc.perform(post("/api/msgidem/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(checkJson))
                .andExpect(jsonPath("$.data.remainingBudget").value(1))
                .andReturn();

        JsonNode checkJsonNode = objectMapper.readTree(checkResult.getResponse().getContentAsString());
        String compositeKey = checkJsonNode.get("data").get("compositeKey").asText();

        MsgIdemApiResponse.MarkFailureRequest failRequest =
                new MsgIdemApiResponse.MarkFailureRequest(compositeKey, "Network timeout", 3600L, 1);
        String failJson = objectMapper.writeValueAsString(failRequest);

        MvcResult fail1 = mockMvc.perform(post("/api/msgidem/mark-failure")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(failJson))
                .andExpect(jsonPath("$.data.state").value("RETRYING"))
                .andExpect(jsonPath("$.data.retryCount").value(1))
                .andExpect(jsonPath("$.data.remainingBudget").value(0))
                .andReturn();

        MvcResult fail2 = mockMvc.perform(post("/api/msgidem/mark-failure")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(failJson))
                .andExpect(jsonPath("$.data.state").value("DEAD_LETTER"))
                .andExpect(jsonPath("$.data.deadLetterReason").value("RETRY_BUDGET_EXHAUSTED"))
                .andReturn();
    }

    @Test
    void testCheckWithNullBusinessKeyReturnsError() throws Exception {
        MsgIdemApiRequest request = new MsgIdemApiRequest(
                null,
                "delivery-http-4",
                "test",
                Map.of(),
                3600L,
                3
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/msgidem/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testCheckWithInvalidBusinessKeyReturnsError() throws Exception {
        MsgIdemApiRequest request = new MsgIdemApiRequest(
                "invalid key with spaces",
                "delivery-http-5",
                "test",
                Map.of(),
                3600L,
                3
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/msgidem/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_BUSINESS_KEY"));
    }

    @Test
    void testQueryUnknownKeyReturnsError() throws Exception {
        MsgIdemApiResponse.QueryRequest queryRequest =
                new MsgIdemApiResponse.QueryRequest("unknown-key", 3600L, 3);
        String queryJson = objectMapper.writeValueAsString(queryRequest);

        mockMvc.perform(post("/api/msgidem/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(queryJson))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.errorCode").value("KEY_NOT_FOUND"));
    }

    @Test
    void testAssembleDeadLetterEndpoint() throws Exception {
        Map<String, Object> request = Map.of(
                "businessKey", "order-dlq-1",
                "deliveryId", "delivery-dlq-1",
                "reason", "PROCESSING_ERROR",
                "originalMessage", "{\"data\":\"test\"}",
                "metadata", Map.of("source", "http-test")
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/msgidem/assemble-dead-letter")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.businessKey").value("order-dlq-1"))
                .andExpect(jsonPath("$.data.deliveryId").value("delivery-dlq-1"))
                .andExpect(jsonPath("$.data.reason").value("PROCESSING_ERROR"));
    }

    @Test
    void testMarkSuccessWithNullCompositeKey() throws Exception {
        MsgIdemApiResponse.MarkSuccessRequest request =
                new MsgIdemApiResponse.MarkSuccessRequest(null, 3600L, 3);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/msgidem/mark-success")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }
}
