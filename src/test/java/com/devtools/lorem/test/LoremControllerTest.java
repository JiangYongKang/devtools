package com.devtools.lorem.test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
class LoremControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testGenerateByParagraphsSuccess() throws Exception {
        String requestBody = """
                {
                    "paragraphCount": 2,
                    "charsPerParagraph": 100,
                    "language": "ZH",
                    "seed": 42
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/lorem/byParagraphs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalParagraphs").value(2))
                .andExpect(jsonPath("$.data.language").value("ZH"))
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(responseBody);

        assertTrue(json.get("success").asBoolean());
        assertNotNull(json.get("data").get("text"));
        assertFalse(json.get("data").get("text").asText().isEmpty());
        assertTrue(json.get("errorCode") == null || json.get("errorCode").isNull());
    }

    @Test
    void testGenerateByParagraphsWithEnglish() throws Exception {
        String requestBody = """
                {
                    "paragraphCount": 1,
                    "charsPerParagraph": 200,
                    "language": "EN",
                    "countMode": "CHARS_ONLY",
                    "seed": 123
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/lorem/byParagraphs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.language").value("EN"))
                .andExpect(jsonPath("$.data.countMode").value("CHARS_ONLY"))
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(responseBody);

        String text = json.get("data").get("text").asText();
        assertFalse(text.isEmpty());
    }

    @Test
    void testGenerateByParagraphsWithTitle() throws Exception {
        String requestBody = """
                {
                    "paragraphCount": 2,
                    "charsPerParagraph": 100,
                    "includeTitle": true,
                    "seed": 1
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/lorem/byParagraphs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(responseBody);

        assertTrue(json.get("success").asBoolean());
        assertTrue(json.get("data").get("text").asText().contains("\n\n"));
    }

    @Test
    void testGenerateByParagraphsInvalidParameter() throws Exception {
        String requestBody = """
                {
                    "paragraphCount": 0,
                    "charsPerParagraph": 100
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/lorem/byParagraphs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_PARAMETER"))
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(responseBody);

        assertFalse(json.get("success").asBoolean());
        assertNotNull(json.get("errorMessage"));
    }

    @Test
    void testGenerateByParagraphsExceedsLimit() throws Exception {
        String requestBody = """
                {
                    "paragraphCount": 100,
                    "charsPerParagraph": 1000,
                    "maxTotalChars": 10000
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/lorem/byParagraphs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("EXCEEDS_LIMIT"))
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(responseBody);

        assertFalse(json.get("success").asBoolean());
        assertTrue(json.get("errorMessage").asText().contains("exceeds"));
    }

    @Test
    void testGenerateByParagraphsMutuallyExclusive() throws Exception {
        String requestBody = """
                {
                    "paragraphCount": 3,
                    "totalChars": 1000,
                    "charsPerParagraph": 100
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/lorem/byParagraphs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("MUTUALLY_EXCLUSIVE"))
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(responseBody);

        assertFalse(json.get("success").asBoolean());
    }

    @Test
    void testGenerateByTotalCharsSuccess() throws Exception {
        String requestBody = """
                {
                    "totalChars": 500,
                    "language": "ZH",
                    "seed": 999
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/lorem/byTotalChars")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.language").value("ZH"))
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(responseBody);

        assertTrue(json.get("success").asBoolean());
        assertNotNull(json.get("data").get("text"));
        assertTrue(json.get("data").get("charsCounted").asInt() >= 10);
    }

    @Test
    void testGenerateByTotalCharsWithEnglish() throws Exception {
        String requestBody = """
                {
                    "totalChars": 300,
                    "language": "EN",
                    "countMode": "CHARS_WITH_SPACES",
                    "seed": 42
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/lorem/byTotalChars")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.countMode").value("CHARS_WITH_SPACES"))
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(responseBody);

        assertTrue(json.get("success").asBoolean());
        assertFalse(json.get("data").get("text").asText().isEmpty());
    }

    @Test
    void testGenerateByTotalCharsInvalidTooSmall() throws Exception {
        String requestBody = """
                {
                    "totalChars": 5
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/lorem/byTotalChars")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_PARAMETER"))
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(responseBody);

        assertFalse(json.get("success").asBoolean());
    }

    @Test
    void testGenerateByTotalCharsExceedsLimit() throws Exception {
        String requestBody = """
                {
                    "totalChars": 100000,
                    "maxTotalChars": 50000
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/lorem/byTotalChars")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("EXCEEDS_LIMIT"))
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(responseBody);

        assertFalse(json.get("success").asBoolean());
    }

    @Test
    void testGenerateByTotalCharsMutuallyExclusiveWithParagraphCount() throws Exception {
        String requestBody = """
                {
                    "totalChars": 1000,
                    "paragraphCount": 3
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/lorem/byTotalChars")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("MUTUALLY_EXCLUSIVE"))
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(responseBody);

        assertFalse(json.get("success").asBoolean());
    }

    @Test
    void testResponseStructure() throws Exception {
        String requestBody = """
                {
                    "paragraphCount": 1,
                    "charsPerParagraph": 50,
                    "seed": 1
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/lorem/byParagraphs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").exists())
                .andExpect(jsonPath("$.data").exists())
                .andExpect(jsonPath("$.data.text").exists())
                .andExpect(jsonPath("$.data.totalParagraphs").exists())
                .andExpect(jsonPath("$.data.totalChars").exists())
                .andExpect(jsonPath("$.data.charsCounted").exists())
                .andExpect(jsonPath("$.data.language").exists())
                .andExpect(jsonPath("$.data.countMode").exists())
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(responseBody);

        assertTrue(json.has("success"));
        assertTrue(json.has("data"));
        assertTrue(json.has("errorCode"));
        assertTrue(json.has("errorMessage"));
    }

    @Test
    void testErrorResponseStructure() throws Exception {
        String requestBody = """
                {
                    "paragraphCount": -1
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/lorem/byParagraphs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").isEmpty())
                .andExpect(jsonPath("$.errorCode").exists())
                .andExpect(jsonPath("$.errorMessage").exists())
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(responseBody);

        assertFalse(json.get("success").asBoolean());
        assertTrue(json.get("data").isNull());
        assertNotNull(json.get("errorCode").asText());
        assertNotNull(json.get("errorMessage").asText());
    }
}
