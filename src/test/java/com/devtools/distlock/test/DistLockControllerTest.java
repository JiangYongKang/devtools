package com.devtools.distlock.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;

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
class DistLockControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testAcquireReleaseSuccessFlow() throws Exception {
        String acquireBody = "{\"key\": \"api-test-resource\", \"ttlSeconds\": 30}";

        MvcResult acquireResult = mockMvc.perform(post("/api/distlock/acquire")
                .contentType(MediaType.APPLICATION_JSON)
                .content(acquireBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.acquired", is(true)))
                .andExpect(jsonPath("$.data.token", notNullValue()))
                .andExpect(jsonPath("$.data.key", is("api-test-resource")))
                .andReturn();

        ObjectMapper mapper = new ObjectMapper();
        JsonNode acquireJson = mapper.readTree(acquireResult.getResponse().getContentAsString());
        String token = acquireJson.path("data").path("token").asText();

        String releaseBody = "{\"key\": \"api-test-resource\", \"token\": \"" + token + "\"}";

        mockMvc.perform(post("/api/distlock/release")
                .contentType(MediaType.APPLICATION_JSON)
                .content(releaseBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.released", is(true)));
    }

    @Test
    void testReleaseWrongToken() throws Exception {
        String acquireBody = "{\"key\": \"wrong-token-test\", \"ttlSeconds\": 30}";

        mockMvc.perform(post("/api/distlock/acquire")
                .contentType(MediaType.APPLICATION_JSON)
                .content(acquireBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.acquired", is(true)));

        String wrongTokenBody = "{\"key\": \"wrong-token-test\", \"token\": \"00000000000000000000000000000000\"}";

        mockMvc.perform(post("/api/distlock/release")
                .contentType(MediaType.APPLICATION_JSON)
                .content(wrongTokenBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.errorCode", is("WRONG_TOKEN")));
    }

    @Test
    void testAcquireNullKey() throws Exception {
        String body = "{\"ttlSeconds\": 30}";

        mockMvc.perform(post("/api/distlock/acquire")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.errorCode", is("NULL_INPUT")));
    }

    @Test
    void testRenewSuccess() throws Exception {
        String acquireBody = "{\"key\": \"renew-test\", \"ttlSeconds\": 30}";

        MvcResult acquireResult = mockMvc.perform(post("/api/distlock/acquire")
                .contentType(MediaType.APPLICATION_JSON)
                .content(acquireBody))
                .andExpect(status().isOk())
                .andReturn();

        ObjectMapper mapper = new ObjectMapper();
        JsonNode acquireJson = mapper.readTree(acquireResult.getResponse().getContentAsString());
        String token = acquireJson.path("data").path("token").asText();

        String renewBody = "{\"key\": \"renew-test\", \"token\": \"" + token + "\"}";

        mockMvc.perform(post("/api/distlock/renew")
                .contentType(MediaType.APPLICATION_JSON)
                .content(renewBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.renewed", is(true)))
                .andExpect(jsonPath("$.data.renewCount", is(1)));
    }

    @Test
    void testReleaseEmptyToken() throws Exception {
        String body = "{\"key\": \"empty-token-test\", \"token\": \"   \"}";

        mockMvc.perform(post("/api/distlock/release")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.errorCode", is("EMPTY_TOKEN")));
    }

    @Test
    void testKeyTooLong() throws Exception {
        StringBuilder longKey = new StringBuilder();
        for (int i = 0; i < 250; i++) {
            longKey.append('a');
        }
        String body = "{\"key\": \"" + longKey + "\", \"ttlSeconds\": 30}";

        mockMvc.perform(post("/api/distlock/acquire")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.errorCode", is("KEY_TOO_LONG")));
    }
}
