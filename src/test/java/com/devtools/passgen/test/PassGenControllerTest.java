package com.devtools.passgen.test;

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
class PassGenControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testGenerateDefaultSuccess() throws Exception {
        String requestBody = """
                {
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/passgen/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.passwords").isArray())
                .andExpect(jsonPath("$.data.passwords.length()").value(1))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        String password = json.get("data").get("passwords").get(0).asText();
        assertEquals(16, password.length());
    }

    @Test
    void testGenerateWithCustomParams() throws Exception {
        String requestBody = """
                {
                    "length": 24,
                    "includeUpperCase": true,
                    "includeLowerCase": true,
                    "includeNumbers": true,
                    "includeSymbols": true,
                    "excludeAmbiguous": true,
                    "count": 3
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/passgen/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.count").value(3))
                .andExpect(jsonPath("$.data.length").value(24))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        JsonNode passwords = json.get("data").get("passwords");
        assertEquals(3, passwords.size());
        for (JsonNode pwd : passwords) {
            assertEquals(24, pwd.asText().length());
        }
    }

    @Test
    void testGenerateWithSeedDeterministic() throws Exception {
        String requestBody = """
                {
                    "length": 20,
                    "seed": 123456
                }
                """;

        MvcResult result1 = mockMvc.perform(post("/api/passgen/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andReturn();

        MvcResult result2 = mockMvc.perform(post("/api/passgen/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode json1 = objectMapper.readTree(result1.getResponse().getContentAsString());
        JsonNode json2 = objectMapper.readTree(result2.getResponse().getContentAsString());

        String pwd1 = json1.get("data").get("passwords").get(0).asText();
        String pwd2 = json2.get("data").get("passwords").get(0).asText();

        assertEquals(pwd1, pwd2);
    }

    @Test
    void testGenerateNoCharacterClassError() throws Exception {
        String requestBody = """
                {
                    "length": 16,
                    "includeUpperCase": false,
                    "includeLowerCase": false,
                    "includeNumbers": false,
                    "includeSymbols": false
                }
                """;

        mockMvc.perform(post("/api/passgen/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NO_CHARACTER_CLASS"));
    }

    @Test
    void testGenerateLengthOutOfBoundsError() throws Exception {
        String requestBody = """
                {
                    "length": 200
                }
                """;

        mockMvc.perform(post("/api/passgen/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("LENGTH_OUT_OF_BOUNDS"));
    }

    @Test
    void testGenerateCountExceedMaxError() throws Exception {
        String requestBody = """
                {
                    "count": 500
                }
                """;

        mockMvc.perform(post("/api/passgen/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_COUNT"));
    }

    @Test
    void testGenerateMutuallyExclusiveRulesError() throws Exception {
        String requestBody = """
                {
                    "length": 3,
                    "includeUpperCase": true,
                    "includeLowerCase": true,
                    "includeNumbers": true,
                    "includeSymbols": true
                }
                """;

        mockMvc.perform(post("/api/passgen/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("MUTUALLY_EXCLUSIVE_RULES"));
    }

    @Test
    void testGenerateWithForbiddenSubstrings() throws Exception {
        String requestBody = """
                {
                    "length": 12,
                    "includeUpperCase": false,
                    "includeLowerCase": true,
                    "includeNumbers": false,
                    "includeSymbols": false,
                    "forbiddenSubstrings": ["abc", "def"],
                    "count": 5,
                    "seed": 42
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/passgen/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        JsonNode passwords = json.get("data").get("passwords");

        for (JsonNode pwd : passwords) {
            String password = pwd.asText();
            assertFalse(password.contains("abc"));
            assertFalse(password.contains("def"));
        }
    }

    @Test
    void testResponseStructureSuccess() throws Exception {
        String requestBody = """
                {
                    "length": 16
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/passgen/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());

        assertTrue(json.has("success"));
        assertTrue(json.has("data"));
        assertTrue(json.get("success").asBoolean());

        JsonNode data = json.get("data");
        assertTrue(data.has("passwords"));
        assertTrue(data.has("count"));
        assertTrue(data.has("length"));
        assertTrue(data.has("strength"));
        assertTrue(data.has("entropyBits"));
    }

    @Test
    void testResponseStructureError() throws Exception {
        String requestBody = """
                {
                    "length": 200
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/passgen/generate")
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
    void testMinMaxLengthBounds() throws Exception {
        String requestBody = """
                {
                    "minLength": 20,
                    "maxLength": 10
                }
                """;

        mockMvc.perform(post("/api/passgen/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_LENGTH"));
    }
}
