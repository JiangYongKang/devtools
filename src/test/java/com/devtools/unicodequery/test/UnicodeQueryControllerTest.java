package com.devtools.unicodequery.test;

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
class UnicodeQueryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testQueryCodepointSuccess() throws Exception {
        String requestBody = """
                {
                    "codepoint": 65
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/unicode/query/codepoint")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.codepoint").value(65))
                .andExpect(jsonPath("$.data.hexCodepoint").value("U+0041"))
                .andExpect(jsonPath("$.data.character").value("A"))
                .andExpect(jsonPath("$.data.name").value("LATIN CAPITAL LETTER A"))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        assertTrue(json.get("success").asBoolean());
        assertEquals("LATIN", json.get("data").get("script").asText());
    }

    @Test
    void testQueryCodepointInvalidError() throws Exception {
        String requestBody = """
                {
                    "codepoint": -1
                }
                """;

        mockMvc.perform(post("/api/unicode/query/codepoint")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_CODEPOINT"))
                .andExpect(jsonPath("$.errorMessage").exists())
                .andExpect(jsonPath("$.errorDetail").exists());
    }

    @Test
    void testQueryCodepointSurrogateError() throws Exception {
        String requestBody = """
                {
                    "codepoint": 55296
                }
                """;

        mockMvc.perform(post("/api/unicode/query/codepoint")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("SURROGATE_CODEPOINT"));
    }

    @Test
    void testQueryCodepointNullInput() throws Exception {
        String requestBody = """
                {
                    "codepoint": null
                }
                """;

        mockMvc.perform(post("/api/unicode/query/codepoint")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testQuerySurrogatePairSuccess() throws Exception {
        String requestBody = """
                {
                    "highSurrogate": 55357,
                    "lowSurrogate": 56842
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/unicode/query/surrogate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.codepoint").value(128522))
                .andExpect(jsonPath("$.data.isSurrogate").value(true))
                .andExpect(jsonPath("$.data.highSurrogate").value(55357))
                .andExpect(jsonPath("$.data.lowSurrogate").value(56842))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        assertTrue(json.get("data").get("name").asText().contains("SMILING"));
    }

    @Test
    void testQuerySurrogatePairInvalidHigh() throws Exception {
        String requestBody = """
                {
                    "highSurrogate": 65,
                    "lowSurrogate": 56320
                }
                """;

        mockMvc.perform(post("/api/unicode/query/surrogate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("HIGH_SURROGATE_EXPECTED"));
    }

    @Test
    void testQueryCharacterSuccess() throws Exception {
        String requestBody = """
                {
                    "input": "中"
                }
                """;

        mockMvc.perform(post("/api/unicode/query/character")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.codepoint").value(20013))
                .andExpect(jsonPath("$.data.character").value("中"));
    }

    @Test
    void testQueryCharacterNullInput() throws Exception {
        String requestBody = """
                {
                    "input": null
                }
                """;

        mockMvc.perform(post("/api/unicode/query/character")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testDecomposeStringSuccess() throws Exception {
        String requestBody = """
                {
                    "input": "AB"
                }
                """;

        mockMvc.perform(post("/api/unicode/query/decompose")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].codepoint").value(65))
                .andExpect(jsonPath("$.data[1].codepoint").value(66));
    }

    @Test
    void testSearchByNameSuccess() throws Exception {
        String requestBody = """
                {
                    "nameFragment": "ARROW",
                    "maxResults": 5
                }
                """;

        mockMvc.perform(post("/api/unicode/query/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.length()").value(org.hamcrest.Matchers.greaterThan(0)));
    }

    @Test
    void testSearchByNameEmptyResult() throws Exception {
        String requestBody = """
                {
                    "nameFragment": "ZZZ_NONEXISTENT_XXX_12345",
                    "maxResults": 5
                }
                """;

        mockMvc.perform(post("/api/unicode/query/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void testSearchByNameTooLong() throws Exception {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 201; i++) {
            sb.append("A");
        }
        String requestBody = "{\"nameFragment\": \"" + sb.toString() + "\"}";

        mockMvc.perform(post("/api/unicode/query/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NAME_FRAGMENT_TOO_LONG"));
    }

    @Test
    void testGenericQueryCodepoint() throws Exception {
        String requestBody = """
                {
                    "queryType": "CODEPOINT",
                    "codepoint": 65
                }
                """;

        mockMvc.perform(post("/api/unicode/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.codepoint").value(65));
    }

    @Test
    void testGenericQueryInvalidType() throws Exception {
        String requestBody = """
                {
                    "queryType": "INVALID_TYPE",
                    "codepoint": 65
                }
                """;

        mockMvc.perform(post("/api/unicode/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_QUERY_TYPE"));
    }

    @Test
    void testBatchQuerySuccess() throws Exception {
        String requestBody = """
                {
                    "items": [
                        {
                            "queryType": "CODEPOINT",
                            "codepoint": 65
                        },
                        {
                            "queryType": "CODEPOINT",
                            "codepoint": 66
                        }
                    ],
                    "failFast": false
                }
                """;

        mockMvc.perform(post("/api/unicode/batch/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allSuccess").value(true))
                .andExpect(jsonPath("$.data.totalCount").value(2))
                .andExpect(jsonPath("$.data.successCount").value(2))
                .andExpect(jsonPath("$.data.failureCount").value(0));
    }

    @Test
    void testBatchQueryPartialFailure() throws Exception {
        String requestBody = """
                {
                    "items": [
                        {
                            "queryType": "CODEPOINT",
                            "codepoint": 65
                        },
                        {
                            "queryType": "CODEPOINT",
                            "codepoint": -1
                        },
                        {
                            "queryType": "CODEPOINT",
                            "codepoint": 66
                        }
                    ],
                    "failFast": false
                }
                """;

        mockMvc.perform(post("/api/unicode/batch/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allSuccess").value(false))
                .andExpect(jsonPath("$.data.totalCount").value(3))
                .andExpect(jsonPath("$.data.successCount").value(2))
                .andExpect(jsonPath("$.data.failureCount").value(1))
                .andExpect(jsonPath("$.data.items[1].errorCode").value("INVALID_CODEPOINT"));
    }

    @Test
    void testBatchQueryTooLarge() throws Exception {
        StringBuilder items = new StringBuilder();
        items.append("[");
        for (int i = 0; i < 101; i++) {
            if (i > 0) items.append(",");
            items.append("{\"queryType\":\"CODEPOINT\",\"codepoint\":65}");
        }
        items.append("]");
        String requestBody = "{\"items\":" + items.toString() + "}";

        mockMvc.perform(post("/api/unicode/batch/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("BATCH_TOO_LARGE"));
    }

    @Test
    void testResponseStructureSuccess() throws Exception {
        String requestBody = """
                {
                    "codepoint": 65
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/unicode/query/codepoint")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());

        assertTrue(json.has("success"));
        assertTrue(json.has("data"));
        assertTrue(json.get("success").asBoolean());

        JsonNode data = json.get("data");
        assertTrue(data.has("codepoint"));
        assertTrue(data.has("hexCodepoint"));
        assertTrue(data.has("character"));
        assertTrue(data.has("name"));
        assertTrue(data.has("category"));
        assertTrue(data.has("block"));
    }

    @Test
    void testResponseStructureError() throws Exception {
        String requestBody = """
                {
                    "codepoint": -1
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/unicode/query/codepoint")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());

        assertTrue(json.has("success"));
        assertTrue(json.has("errorCode"));
        assertTrue(json.has("errorMessage"));
        assertTrue(json.has("errorDetail"));
        assertFalse(json.get("success").asBoolean());
        assertNotNull(json.get("errorCode").asText());
        assertNotNull(json.get("errorMessage").asText());
    }

    @Test
    void testQueryTypeCaseInsensitive() throws Exception {
        String requestBody = """
                {
                    "queryType": "codepoint",
                    "codepoint": 65
                }
                """;

        mockMvc.perform(post("/api/unicode/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.codepoint").value(65));
    }

    @Test
    void testSearchWithCaseSensitiveFalse() throws Exception {
        String requestBody = """
                {
                    "nameFragment": "arrow",
                    "caseSensitive": false,
                    "maxResults": 5
                }
                """;

        mockMvc.perform(post("/api/unicode/query/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.length()").value(org.hamcrest.Matchers.greaterThan(0)));
    }
}
