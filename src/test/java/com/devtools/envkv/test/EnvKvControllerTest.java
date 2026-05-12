package com.devtools.envkv.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
class EnvKvControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testParseSuccess() throws Exception {
        String content = """
                DB_HOST=localhost
                DB_PORT=5432
                DB_NAME=myapp
                """;
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of("content", content)
        );

        MvcResult result = mockMvc.perform(post("/api/envkv/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.entries").isArray())
                .andExpect(jsonPath("$.errorCode").doesNotExist())
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(responseBody);

        assertTrue(json.get("success").asBoolean());
        assertTrue(json.get("errorCode") == null || json.get("errorCode").isNull());
        assertEquals(3, json.get("data").get("entries").size());
    }

    @Test
    void testParseWithDuplicates() throws Exception {
        String content = """
                KEY1=first
                KEY2=second
                KEY1=third
                """;
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of("content", content)
        );

        MvcResult result = mockMvc.perform(post("/api/envkv/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.duplicates").isArray())
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(responseBody);

        assertEquals(2, json.get("data").get("entries").size());
        assertEquals(1, json.get("data").get("duplicates").size());

        JsonNode dup = json.get("data").get("duplicates").get(0);
        assertEquals("KEY1", dup.get("key").asText());
        assertEquals(1, dup.get("firstLineNumber").asInt());
        assertEquals(3, dup.get("duplicateLineNumbers").get(0).asInt());
        assertEquals(2, dup.get("totalOccurrences").asInt());
    }

    @Test
    void testParseWithOptions() throws Exception {
        String content = """
                export EXPORTED=value1
                ; comment with custom prefix
                NOT_EXPORTED=value2
                """;
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of(
                        "content", content,
                        "stripExportPrefix", true,
                        "commentPrefix", ";"
                )
        );

        MvcResult result = mockMvc.perform(post("/api/envkv/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(responseBody);

        assertEquals(2, json.get("data").get("entries").size());
        assertEquals(1, json.get("data").get("commentLines").asInt());
        assertEquals("EXPORTED", json.get("data").get("entries").get(0).get("key").asText());
    }

    @Test
    void testParseNullContentError() throws Exception {
        String requestBody = """
                {
                    "content": null
                }
                """;

        mockMvc.perform(post("/api/envkv/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testParseInvalidLineError() throws Exception {
        String requestBody = """
                {
                    "content": "NO_EQUALS_SIGN"
                }
                """;

        mockMvc.perform(post("/api/envkv/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_LINE"))
                .andExpect(jsonPath("$.lineNumber").exists());
    }

    @Test
    void testParseInputTooLargeError() throws Exception {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 300; i++) {
            sb.append("KEY").append(i).append("=value").append(i).append("\n");
        }
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of(
                        "content", sb.toString(),
                        "maxInputSizeKb", 1
                )
        );

        mockMvc.perform(post("/api/envkv/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INPUT_TOO_LARGE"));
    }

    @Test
    void testParseLineTooLongError() throws Exception {
        String longValue = "a".repeat(5000);
        String content = "LONG_KEY=" + longValue;
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of(
                        "content", content,
                        "maxLineLength", 100
                )
        );

        mockMvc.perform(post("/api/envkv/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("LINE_TOO_LONG"))
                .andExpect(jsonPath("$.lineNumber").value(1));
    }

    @Test
    void testParseUnterminatedQuoteError() throws Exception {
        String requestBody = """
                {
                    "content": "UNTERMINATED=\\"missing quote"
                }
                """;

        mockMvc.perform(post("/api/envkv/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("UNTERMINATED_QUOTE"))
                .andExpect(jsonPath("$.snippet").exists());
    }

    @Test
    void testResponseStructureSuccess() throws Exception {
        String content = """
                KEY1=value1
                KEY2=value2
                """;
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of("content", content)
        );

        MvcResult result = mockMvc.perform(post("/api/envkv/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());

        assertTrue(json.has("success"));
        assertTrue(json.has("data"));
        assertTrue(json.get("success").asBoolean());

        JsonNode data = json.get("data");
        assertTrue(data.has("entries"));
        assertTrue(data.has("duplicates"));
        assertTrue(data.has("totalLines"));
        assertTrue(data.has("parsedLines"));
        assertTrue(data.has("commentLines"));
        assertTrue(data.has("emptyLines"));
    }

    @Test
    void testResponseStructureError() throws Exception {
        String requestBody = """
                {
                    "content": "INVALID@KEY=value"
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/envkv/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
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
    void testParseWithQuotesAndComments() throws Exception {
        String content = """
                # Database configuration
                DB_HOST='localhost'
                DB_USER="admin"
                DB_PASSWORD=secret123 # inline comment
                """;
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of("content", content)
        );

        MvcResult result = mockMvc.perform(post("/api/envkv/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(responseBody);

        assertTrue(json.get("success").asBoolean());
        assertEquals(3, json.get("data").get("entries").size());
        assertEquals(1, json.get("data").get("commentLines").asInt());

        JsonNode entries = json.get("data").get("entries");
        assertEquals("DB_HOST", entries.get(0).get("key").asText());
        assertEquals("localhost", entries.get(0).get("value").asText());
        assertTrue(entries.get(0).get("hasQuotes").asBoolean());
        assertEquals("SINGLE", entries.get(0).get("quoteType").asText());

        assertEquals("secret123", entries.get(2).get("value").asText());
    }
}
