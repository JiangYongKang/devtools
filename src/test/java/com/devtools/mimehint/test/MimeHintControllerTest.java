package com.devtools.mimehint.test;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
class MimeHintControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testExtensionToMime_Success() throws Exception {
        String requestBody = """
                {
                    "keys": ["html", ".CSS", "PDF"]
                }
                """;

        mockMvc.perform(post("/api/mimehint/extension-to-mime")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalKeys").value(3))
                .andExpect(jsonPath("$.data.matchedCount").value(3))
                .andExpect(jsonPath("$.data.unknownCount").value(0))
                .andExpect(jsonPath("$.data.results[0].primaryValue").value("text/html"))
                .andExpect(jsonPath("$.data.results[1].primaryValue").value("text/css"))
                .andExpect(jsonPath("$.data.results[2].primaryValue").value("application/pdf"));
    }

    @Test
    void testMimeToExtension_Success() throws Exception {
        String requestBody = """
                {
                    "keys": ["application/json", "TEXT/HTML; charset=utf-8"]
                }
                """;

        mockMvc.perform(post("/api/mimehint/mime-to-extension")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalKeys").value(2))
                .andExpect(jsonPath("$.data.matchedCount").value(2))
                .andExpect(jsonPath("$.data.results[0].primaryValue").value("json"))
                .andExpect(jsonPath("$.data.results[1].primaryValue").value("htm"));
    }

    @Test
    void testGenericQuery_ExtensionToMime() throws Exception {
        String requestBody = """
                {
                    "direction": "EXTENSION_TO_MIME",
                    "keys": ["png", "svg"]
                }
                """;

        mockMvc.perform(post("/api/mimehint/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalKeys").value(2))
                .andExpect(jsonPath("$.data.results[0].primaryValue").value("image/png"))
                .andExpect(jsonPath("$.data.results[1].primaryValue").value("image/svg+xml"));
    }

    @Test
    void testGenericQuery_MimeToExtension() throws Exception {
        String requestBody = """
                {
                    "direction": "MIME_TO_EXTENSION",
                    "keys": ["image/jpeg"]
                }
                """;

        mockMvc.perform(post("/api/mimehint/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.results[0].primaryValue").value("jpeg"));
    }

    @Test
    void testQuery_WithUnknownKey() throws Exception {
        String requestBody = """
                {
                    "direction": "EXTENSION_TO_MIME",
                    "keys": ["html", "unknownxyz123", "css"]
                }
                """;

        mockMvc.perform(post("/api/mimehint/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalKeys").value(3))
                .andExpect(jsonPath("$.data.matchedCount").value(2))
                .andExpect(jsonPath("$.data.unknownCount").value(1))
                .andExpect(jsonPath("$.data.results[0].found").value(true))
                .andExpect(jsonPath("$.data.results[1].found").value(false))
                .andExpect(jsonPath("$.data.results[1].unknownReason").value("Unknown extension"))
                .andExpect(jsonPath("$.data.results[2].found").value(true));
    }

    @Test
    void testQuery_WithAmbiguityStrategy() throws Exception {
        String requestBody = """
                {
                    "direction": "MIME_TO_EXTENSION",
                    "keys": ["text/plain"],
                    "ambiguityStrategy": "ALL"
                }
                """;

        mockMvc.perform(post("/api/mimehint/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.results[0].found").value(true));
    }

    @Test
    void testQuery_EmptyKeys() throws Exception {
        String requestBody = """
                {
                    "direction": "EXTENSION_TO_MIME",
                    "keys": []
                }
                """;

        mockMvc.perform(post("/api/mimehint/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalKeys").value(0))
                .andExpect(jsonPath("$.data.matchedCount").value(0))
                .andExpect(jsonPath("$.data.unknownCount").value(0))
                .andExpect(jsonPath("$.data.results").isArray())
                .andExpect(jsonPath("$.data.results.length()").value(0));
    }

    @Test
    void testError_NullKeys() throws Exception {
        String requestBody = """
                {
                    "direction": "EXTENSION_TO_MIME"
                }
                """;

        mockMvc.perform(post("/api/mimehint/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testError_InvalidDirection() throws Exception {
        String requestBody = """
                {
                    "direction": "INVALID_DIRECTION",
                    "keys": ["html"]
                }
                """;

        mockMvc.perform(post("/api/mimehint/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_DIRECTION"));
    }

    @Test
    void testError_TooManyKeys() throws Exception {
        StringBuilder keys = new StringBuilder();
        keys.append("[");
        for (int i = 0; i < 201; i++) {
            if (i > 0) keys.append(",");
            keys.append("\"html\"");
        }
        keys.append("]");

        String requestBody = "{\"direction\":\"EXTENSION_TO_MIME\",\"keys\":" + keys.toString() + "}";

        mockMvc.perform(post("/api/mimehint/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("TOO_MANY_KEYS"));
    }

    @Test
    void testGetMeta() throws Exception {
        mockMvc.perform(get("/api/mimehint/meta"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.tableVersion").value("1.0.0"))
                .andExpect(jsonPath("$.data.maxKeyCount").value(200))
                .andExpect(jsonPath("$.data.maxKeyLength").value(256));
    }

    @Test
    void testResponseStructure_Success() throws Exception {
        String requestBody = """
                {
                    "keys": ["html"]
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/mimehint/extension-to-mime")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());

        assertTrue(json.has("success"));
        assertTrue(json.has("data"));
        assertTrue(json.get("success").asBoolean());

        JsonNode data = json.get("data");
        assertTrue(data.has("tableVersion"));
        assertTrue(data.has("totalKeys"));
        assertTrue(data.has("matchedCount"));
        assertTrue(data.has("unknownCount"));
        assertTrue(data.has("results"));
    }

    @Test
    void testResponseStructure_Error() throws Exception {
        String requestBody = """
                {
                    "direction": "INVALID",
                    "keys": ["html"]
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/mimehint/query")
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
    void testDirectionCaseInsensitive() throws Exception {
        String requestBody = """
                {
                    "direction": "extension_to_mime",
                    "keys": ["html"]
                }
                """;

        mockMvc.perform(post("/api/mimehint/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void testAmbiguityStrategyCaseInsensitive() throws Exception {
        String requestBody = """
                {
                    "direction": "EXTENSION_TO_MIME",
                    "keys": ["jpg"],
                    "ambiguityStrategy": "all"
                }
                """;

        mockMvc.perform(post("/api/mimehint/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }
}
