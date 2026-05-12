package com.devtools.ignorepat.test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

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
class IgnorePatControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testExplainSuccessWithIncludeExclude() throws Exception {
        List<String> patterns = List.of("*.log", "!important.log", "build/", "/config/secrets.txt");
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of("patterns", patterns)
        );

        MvcResult result = mockMvc.perform(post("/api/ignorepat/explain")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.explanations").isArray())
                .andExpect(jsonPath("$.errorCode").doesNotExist())
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(responseBody);

        assertTrue(json.get("success").asBoolean());
        assertTrue(json.get("errorCode") == null || json.get("errorCode").isNull());
        assertTrue(json.get("data").get("totalPatterns").asInt() == 4);
        assertTrue(json.get("data").get("supportedCount").asInt() == 4);
    }

    @Test
    void testExplainWithCustomLimits() throws Exception {
        List<String> patterns = List.of("*.txt", "*.log");
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of(
                        "patterns", patterns,
                        "maxPatternCount", 5,
                        "maxPatternLength", 100
                )
        );

        mockMvc.perform(post("/api/ignorepat/explain")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalPatterns").value(2));
    }

    @Test
    void testExplainEmptyPatternList() throws Exception {
        List<String> patterns = List.of();
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of("patterns", patterns)
        );

        MvcResult result = mockMvc.perform(post("/api/ignorepat/explain")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        assertTrue(json.get("success").asBoolean());
        assertTrue(json.get("data").get("totalPatterns").asInt() == 0);
        assertTrue(json.get("data").get("explanations").isEmpty());
    }

    @Test
    void testExplainNullPatternsError() throws Exception {
        String requestBody = """
                {
                    "patterns": null
                }
                """;

        mockMvc.perform(post("/api/ignorepat/explain")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testExplainInvalidEscapeError() throws Exception {
        List<String> patterns = List.of("file\\x.txt");
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of("patterns", patterns)
        );

        mockMvc.perform(post("/api/ignorepat/explain")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_ESCAPE"))
                .andExpect(jsonPath("$.patternIndex").value(0));
    }

    @Test
    void testExplainTooManyPatternsError() throws Exception {
        List<String> patterns = java.util.stream.Stream.generate(() -> "*.txt")
                .limit(201)
                .toList();
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of("patterns", patterns)
        );

        mockMvc.perform(post("/api/ignorepat/explain")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("TOO_MANY_PATTERNS"));
    }

    @Test
    void testExplainNegationLimitError() throws Exception {
        List<String> patterns = List.of("!a", "!b", "!c");
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of("patterns", patterns)
        );

        mockMvc.perform(post("/api/ignorepat/explain")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NEGATION_LIMIT_EXCEEDED"))
                .andExpect(jsonPath("$.patternIndex").value(2));
    }

    @Test
    void testResponseStructureSuccess() throws Exception {
        List<String> patterns = List.of("*.log", "build/");
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of("patterns", patterns)
        );

        MvcResult result = mockMvc.perform(post("/api/ignorepat/explain")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());

        assertTrue(json.has("success"));
        assertTrue(json.has("data"));
        assertTrue(json.get("success").asBoolean());

        JsonNode data = json.get("data");
        assertTrue(data.has("totalPatterns"));
        assertTrue(data.has("supportedCount"));
        assertTrue(data.has("unsupportedCount"));
        assertTrue(data.has("explanations"));

        JsonNode explanation = data.get("explanations").get(0);
        assertTrue(explanation.has("pattern"));
        assertTrue(explanation.has("index"));
        assertTrue(explanation.has("supported"));
        assertTrue(explanation.has("isNegation"));
        assertTrue(explanation.has("isDirectoryOnly"));
        assertTrue(explanation.has("effect"));
        assertTrue(explanation.has("detail"));
        assertTrue(explanation.has("unsupportedReason"));
    }

    @Test
    void testResponseStructureError() throws Exception {
        List<String> patterns = List.of("file\\x.txt");
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of("patterns", patterns)
        );

        MvcResult result = mockMvc.perform(post("/api/ignorepat/explain")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());

        assertTrue(json.has("success"));
        assertTrue(json.has("errorCode"));
        assertTrue(json.has("errorMessage"));
        assertTrue(json.has("snippet"));
        assertFalse(json.get("success").asBoolean());
        assertNotNull(json.get("errorCode").asText());
        assertNotNull(json.get("errorMessage").asText());
    }

    @Test
    void testExplainWithMixedSupportedAndUnsupported() throws Exception {
        List<String> patterns = List.of("*.log", "[abc].txt", "build/", "!important.log");
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of("patterns", patterns)
        );

        MvcResult result = mockMvc.perform(post("/api/ignorepat/explain")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        assertTrue(json.get("success").asBoolean());
        assertTrue(json.get("data").get("totalPatterns").asInt() == 4);
        assertTrue(json.get("data").get("supportedCount").asInt() == 3);
        assertTrue(json.get("data").get("unsupportedCount").asInt() == 1);

        JsonNode unsupported = json.get("data").get("explanations").get(1);
        assertFalse(unsupported.get("supported").asBoolean());
        assertNotNull(unsupported.get("unsupportedReason").asText());
    }
}
