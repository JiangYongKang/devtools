package com.devtools.graphqlfmt.test;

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
class GraphqlFmtControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testFormatSuccess() throws Exception {
        String requestBody = """
                {
                    "graphqlString": "query{user(id:1){name age email}}"
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/graphqlfmt/format")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.mode").value("FORMAT"))
                .andExpect(jsonPath("$.errorCode").doesNotExist())
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(responseBody);

        assertTrue(json.get("success").asBoolean());
        assertTrue(json.get("data").get("output").asText().contains("query"));
        assertTrue(json.get("data").get("output").asText().contains("user"));
        assertTrue(json.get("errorCode") == null || json.get("errorCode").isNull());
    }

    @Test
    void testCompressSuccess() throws Exception {
        String graphqlInput = "query {\n  user(id: 1) {\n    name\n    age\n  }\n}";
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of(
                        "graphqlString", graphqlInput
                )
        );

        MvcResult result = mockMvc.perform(post("/api/graphqlfmt/compress")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.mode").value("COMPRESS"))
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(responseBody);

        String output = json.get("data").get("output").asText();
        assertTrue(output.contains("query"));
        assertFalse(output.contains("\n"));
    }

    @Test
    void testFormatWithOptions() throws Exception {
        String requestBody = """
                {
                    "graphqlString": "# comment\\nquery{user{id}}",
                    "indentType": "SPACE",
                    "indentWidth": 4,
                    "commentPolicy": "KEEP_ALL",
                    "descriptionPolicy": "KEEP",
                    "maxInputSizeKb": 1024,
                    "maxNestingDepth": 64
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/graphqlfmt/format")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(responseBody);

        String output = json.get("data").get("output").asText();
        assertTrue(output.contains("# comment"));
        assertTrue(output.contains("    id"));
    }

    @Test
    void testFormatEmptyInputError() throws Exception {
        String requestBody = """
                {
                    "graphqlString": "   "
                }
                """;

        mockMvc.perform(post("/api/graphqlfmt/format")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.errorCode").value("EMPTY_INPUT"));
    }

    @Test
    void testFormatNullInputError() throws Exception {
        String requestBody = """
                {
                    "graphqlString": null
                }
                """;

        mockMvc.perform(post("/api/graphqlfmt/format")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testFormatInvalidCharacterError() throws Exception {
        String requestBody = """
                {
                    "graphqlString": "query{user^invalid}"
                }
                """;

        mockMvc.perform(post("/api/graphqlfmt/format")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_CHARACTER"))
                .andExpect(jsonPath("$.snippet").exists())
                .andExpect(jsonPath("$.lineNumber").exists())
                .andExpect(jsonPath("$.columnNumber").exists());
    }

    @Test
    void testFormatInputTooLargeError() throws Exception {
        String largeQuery = "query{" + "f".repeat(2000) + "}";

        String requestBody = """
                {
                    "graphqlString": "%s",
                    "maxInputSizeKb": 1
                }
                """.formatted(largeQuery);

        mockMvc.perform(post("/api/graphqlfmt/format")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INPUT_TOO_LARGE"));
    }

    @Test
    void testCompressUnterminatedStringError() throws Exception {
        String requestBody = """
                {
                    "graphqlString": "query{user(name:\\"John}"
                }
                """;

        mockMvc.perform(post("/api/graphqlfmt/compress")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("TRUNCATED_INPUT"))
                .andExpect(jsonPath("$.snippet").exists());
    }

    @Test
    void testResponseStructureSuccess() throws Exception {
        String requestBody = """
                {
                    "graphqlString": "{user{id}}"
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/graphqlfmt/format")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());

        assertTrue(json.has("success"));
        assertTrue(json.has("data"));
        assertTrue(json.get("success").asBoolean());

        JsonNode data = json.get("data");
        assertTrue(data.has("output"));
        assertTrue(data.has("originalSize"));
        assertTrue(data.has("outputSize"));
        assertTrue(data.has("mode"));
    }

    @Test
    void testResponseStructureError() throws Exception {
        String requestBody = """
                {
                    "graphqlString": ""
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/graphqlfmt/compress")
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
}
