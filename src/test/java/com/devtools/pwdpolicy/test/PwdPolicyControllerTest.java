package com.devtools.pwdpolicy.test;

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
class PwdPolicyControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testStrongPasswordPasses() throws Exception {
        String requestBody = """
                {
                    "policyVersion": "v1.0",
                    "candidatePassword": "My$tr0ngP@ssword123!"
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/pwdpolicy/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.entropyBits").isNumber())
                .andExpect(jsonPath("$.violations").isArray())
                .andExpect(jsonPath("$.violations.length()").value(0))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        assertTrue(json.get("success").asBoolean());
        assertTrue(json.get("entropyBits").asDouble() > 60.0);
    }

    @Test
    void testWeakPasswordFails() throws Exception {
        String requestBody = """
                {
                    "policyVersion": "v1.0",
                    "candidatePassword": "password"
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/pwdpolicy/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        JsonNode violations = json.get("violations");
        assertTrue(violations.isArray());
        assertTrue(violations.size() > 0);

        boolean hasWeakMatch = false;
        for (JsonNode v : violations) {
            if ("weak_password_match".equals(v.get("type").asText())) {
                hasWeakMatch = true;
                break;
            }
        }
        assertTrue(hasWeakMatch);
    }

    @Test
    void testEntropyBelowMinFails() throws Exception {
        String requestBody = """
                {
                    "policyVersion": "v1.0",
                    "candidatePassword": "aaaaaaaaaaaa"
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/pwdpolicy/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        JsonNode violations = json.get("violations");

        boolean hasEntropy = false;
        for (JsonNode v : violations) {
            if ("entropy_below_min".equals(v.get("type").asText())) {
                hasEntropy = true;
                break;
            }
        }
        assertTrue(hasEntropy);
    }

    @Test
    void testUnknownPolicyVersion() throws Exception {
        String requestBody = """
                {
                    "policyVersion": "v99.unknown",
                    "candidatePassword": "Test@1234"
                }
                """;

        mockMvc.perform(post("/api/pwdpolicy/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testNullPassword() throws Exception {
        String requestBody = """
                {
                    "policyVersion": "v1.0"
                }
                """;

        mockMvc.perform(post("/api/pwdpolicy/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testResponseStructure() throws Exception {
        String requestBody = """
                {
                    "policyVersion": "v1.0",
                    "candidatePassword": "My$tr0ngP@ssword123!"
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/pwdpolicy/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        assertTrue(json.has("success"));
        assertTrue(json.has("policyVersion"));
        assertTrue(json.has("entropyBits"));
        assertTrue(json.has("charLength"));
        assertTrue(json.has("byteLength"));
        assertTrue(json.has("violations"));
    }

    @Test
    void testViolationSeverityInResponse() throws Exception {
        String requestBody = """
                {
                    "policyVersion": "v1.0",
                    "candidatePassword": "pass"
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/pwdpolicy/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        JsonNode violations = json.get("violations");

        assertFalse(violations.isEmpty());

        JsonNode first = violations.get(0);
        assertEquals("critical", first.get("severity").asText());
    }
}
