package com.devtools.jsoncheck.test;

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
class JsonCheckControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testCheckValidObject() throws Exception {
        String requestBody = "{\"jsonText\":\"{\\\"name\\\":\\\"test\\\"}\"}";

        mockMvc.perform(post("/api/jsoncheck/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.valid").value(true))
                .andExpect(jsonPath("$.data.structureType").value("OBJECT"));
    }

    @Test
    void testCheckValidArray() throws Exception {
        String requestBody = "{\"jsonText\":\"[1,2,3]\"}";

        mockMvc.perform(post("/api/jsoncheck/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.structureType").value("ARRAY"));
    }

    @Test
    void testCheckMissingQuoteError() throws Exception {
        String requestBody = "{\"jsonText\":\"{key:\\\"value\\\"}\"}";

        MvcResult result = mockMvc.perform(post("/api/jsoncheck/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("SYNTAX_ERROR"))
                .andExpect(jsonPath("$.lineNumber").value(1))
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(responseBody);

        assertTrue(json.has("lineNumber"));
        assertTrue(json.has("columnNumber"));
        assertTrue(json.has("offset"));
        assertTrue(json.has("offendingSnippet"));
    }

    @Test
    void testCheckTrailingCommaError() throws Exception {
        String requestBody = "{\"jsonText\":\"{\\\"a\\\":1,}\"}";

        mockMvc.perform(post("/api/jsoncheck/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("TRAILING_COMMA"));
    }

    @Test
    void testCheckEmptyJsonText() throws Exception {
        String requestBody = "{\"jsonText\":\"\"}";

        mockMvc.perform(post("/api/jsoncheck/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("EMPTY_INPUT"));
    }

    @Test
    void testCheckNullJsonText() throws Exception {
        String requestBody = "{\"jsonText\":null}";

        mockMvc.perform(post("/api/jsoncheck/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testCheckWithCustomMaxLength() throws Exception {
        String requestBody = "{\"jsonText\":\"\\\"short\\\"\",\"maxLength\":100}";

        mockMvc.perform(post("/api/jsoncheck/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void testCheckWithCustomMaxDepth() throws Exception {
        String requestBody = "{\"jsonText\":\"{\\\"a\\\":{\\\"b\\\":1}}\",\"maxDepth\":10}";

        mockMvc.perform(post("/api/jsoncheck/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void testCheckDepthExceededViaApi() throws Exception {
        String json = "{\"a\":{\"b\":{\"c\":1}}}";
        String requestBody = "{\"jsonText\":" + objectMapper.writeValueAsString(json) + ",\"maxDepth\":2}";

        mockMvc.perform(post("/api/jsoncheck/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("DEPTH_EXCEEDED"));
    }

    @Test
    void testSuccessResponseStructure() throws Exception {
        String requestBody = "{\"jsonText\":\"{\\\"test\\\":123}\"}";

        MvcResult result = mockMvc.perform(post("/api/jsoncheck/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());

        assertTrue(json.has("success"));
        assertTrue(json.has("data"));
        assertTrue(json.get("success").asBoolean());

        JsonNode data = json.get("data");
        assertTrue(data.has("valid"));
        assertTrue(data.has("characterCount"));
        assertTrue(data.has("byteCount"));
        assertTrue(data.has("nestingDepth"));
        assertTrue(data.has("structureType"));
    }

    @Test
    void testErrorResponseStructure() throws Exception {
        String requestBody = "{\"jsonText\":\"{key:1}\"}";

        MvcResult result = mockMvc.perform(post("/api/jsoncheck/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());

        assertTrue(json.has("success"));
        assertTrue(json.has("errorCode"));
        assertTrue(json.has("errorMessage"));
        assertFalse(json.get("success").asBoolean());
        assertNotNull(json.get("errorCode").asText());
        assertNotNull(json.get("errorMessage").asText());
    }

    @Test
    void testMultilineJsonErrorLocation() throws Exception {
        String json = "{\n  \"a\": 1,\n  \"b\": 2,\n  \"c\":\n}";
        String requestBody = "{\"jsonText\":" + objectMapper.writeValueAsString(json) + "}";

        mockMvc.perform(post("/api/jsoncheck/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.lineNumber").value(5));
    }

    @Test
    void testValidPrimitiveValueViaApi() throws Exception {
        String requestBody = "{\"jsonText\":\"\\\"hello\\\"\"}";

        mockMvc.perform(post("/api/jsoncheck/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.structureType").value("PRIMITIVE"));
    }
}
