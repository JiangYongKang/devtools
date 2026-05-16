package com.devtools.shortlink.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
class ShortLinkControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testCreate_Success() throws Exception {
        String requestBody = """
                {
                    "tenantId": "tenant-1",
                    "targetUrl": "https://example.com/page"
                }
                """;

        mockMvc.perform(post("/api/shortlink/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.slug").exists())
                .andExpect(jsonPath("$.data.targetUrl").value("https://example.com/page"))
                .andExpect(jsonPath("$.data.fingerprint").exists())
                .andExpect(jsonPath("$.data.policyVersion").exists());
    }

    @Test
    void testCreate_Error_ReservedWord() throws Exception {
        String requestBody = """
                {
                    "tenantId": "tenant-1",
                    "targetUrl": "https://example.com/page",
                    "customSlug": "admin"
                }
                """;

        mockMvc.perform(post("/api/shortlink/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("RESERVED_WORD"));
    }

    @Test
    void testCreate_Error_BrandConflict() throws Exception {
        String requestBody = """
                {
                    "tenantId": "tenant-1",
                    "targetUrl": "https://example.com/page",
                    "customSlug": "google"
                }
                """;

        mockMvc.perform(post("/api/shortlink/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("BRAND_CONFLICT"));
    }

    @Test
    void testCreate_Error_FileProtocol() throws Exception {
        String requestBody = """
                {
                    "tenantId": "tenant-1",
                    "targetUrl": "file:///etc/passwd"
                }
                """;

        mockMvc.perform(post("/api/shortlink/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("FILE_PROTOCOL"));
    }

    @Test
    void testCreate_Error_PrivateNetwork() throws Exception {
        String requestBody = """
                {
                    "tenantId": "tenant-1",
                    "targetUrl": "http://localhost:8080/admin"
                }
                """;

        mockMvc.perform(post("/api/shortlink/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("PRIVATE_NETWORK"));
    }

    @Test
    void testCreate_Error_InvalidUrl() throws Exception {
        String requestBody = """
                {
                    "tenantId": "tenant-1",
                    "targetUrl": "http://example.com/path with spaces"
                }
                """;

        mockMvc.perform(post("/api/shortlink/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_URL"));
    }

    @Test
    void testGetPolicy() throws Exception {
        mockMvc.perform(get("/api/shortlink/policy"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.policyVersion").exists())
                .andExpect(jsonPath("$.data.alphabetVersion").exists())
                .andExpect(jsonPath("$.data.reservedWordsVersion").exists())
                .andExpect(jsonPath("$.data.maxSlugLength").value(16))
                .andExpect(jsonPath("$.data.minSlugLength").value(6))
                .andExpect(jsonPath("$.data.collisionRetryUpperBound").value(8))
                .andExpect(jsonPath("$.data.reservedWords").isArray())
                .andExpect(jsonPath("$.data.brandConflicts").isArray());
    }

    @Test
    void testResolve_Error_NotFound() throws Exception {
        mockMvc.perform(get("/api/shortlink/resolve/nonexistent123"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("SLUG_NOT_FOUND"));
    }

    @Test
    void testCreateAndResolve_FullFlow() throws Exception {
        String createRequestBody = """
                {
                    "tenantId": "tenant-flow",
                    "targetUrl": "https://example.com/full-flow"
                }
                """;

        MvcResult createResult = mockMvc.perform(post("/api/shortlink/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createRequestBody))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode createJson = objectMapper.readTree(createResult.getResponse().getContentAsString());
        String slug = createJson.get("data").get("slug").asText();

        assertNotNull(slug);
        assertTrue(slug.length() >= 6);

        mockMvc.perform(get("/api/shortlink/resolve/" + slug))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.targetUrl").value("https://example.com/full-flow"));
    }

    @Test
    void testCreate_IdempotentWithKey() throws Exception {
        String requestBody = """
                {
                    "tenantId": "tenant-idem",
                    "targetUrl": "https://example.com/idem",
                    "idemKey": "unique-key-001"
                }
                """;

        MvcResult result1 = mockMvc.perform(post("/api/shortlink/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andReturn();

        MvcResult result2 = mockMvc.perform(post("/api/shortlink/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode json1 = objectMapper.readTree(result1.getResponse().getContentAsString());
        JsonNode json2 = objectMapper.readTree(result2.getResponse().getContentAsString());

        assertEquals(
                json1.get("data").get("slug").asText(),
                json2.get("data").get("slug").asText()
        );
    }

    @Test
    void testCreate_WithCustomSlug() throws Exception {
        String requestBody = """
                {
                    "tenantId": "tenant-custom",
                    "targetUrl": "https://example.com/custom",
                    "customSlug": "mycustomlink"
                }
                """;

        mockMvc.perform(post("/api/shortlink/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.slug").value("mycustomlink"));
    }

    @Test
    void testResponseStructure_Success() throws Exception {
        String requestBody = """
                {
                    "tenantId": "tenant-struct",
                    "targetUrl": "https://example.com/struct"
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/shortlink/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());

        assertTrue(json.has("success"));
        assertTrue(json.has("data"));
        assertTrue(json.get("success").asBoolean());

        JsonNode data = json.get("data");
        assertTrue(data.has("slug"));
        assertTrue(data.has("targetUrl"));
        assertTrue(data.has("tenantId"));
        assertTrue(data.has("fingerprint"));
        assertTrue(data.has("policyVersion"));
    }

    @Test
    void testResponseStructure_Error() throws Exception {
        String requestBody = """
                {
                    "tenantId": "tenant-err",
                    "targetUrl": "file:///bad"
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/shortlink/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());

        assertTrue(json.has("success"));
        assertTrue(json.has("errorCode"));
        assertTrue(json.has("errorMessage"));
        assertFalse(json.get("success").asBoolean());
    }
}
