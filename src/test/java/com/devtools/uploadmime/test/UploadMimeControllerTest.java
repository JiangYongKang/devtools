package com.devtools.uploadmime.test;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Base64;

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
class UploadMimeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testCheck_Success_AgreedType() throws Exception {
        byte[] pngHeader = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        String base64Header = Base64.getEncoder().encodeToString(pngHeader);

        String requestBody = String.format("""
                {
                    "filename": "test.png",
                    "declaredContentType": "image/png",
                    "contentLength": 1024,
                    "headerBytesBase64": "%s"
                }
                """, base64Header);

        mockMvc.perform(post("/api/uploadmime/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allowed").value(true))
                .andExpect(jsonPath("$.data.detectedMimeType").value("image/png"))
                .andExpect(jsonPath("$.data.declaredMimeType").value("image/png"))
                .andExpect(jsonPath("$.data.conflictStatus").value("AGREED"));
    }

    @Test
    void testCheck_Error_TypeConflict() throws Exception {
        byte[] pngHeader = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        String base64Header = Base64.getEncoder().encodeToString(pngHeader);

        String requestBody = String.format("""
                {
                    "filename": "malicious.png",
                    "declaredContentType": "application/pdf",
                    "contentLength": 1024,
                    "headerBytesBase64": "%s"
                }
                """, base64Header);

        mockMvc.perform(post("/api/uploadmime/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("TYPE_CONFLICT"))
                .andExpect(jsonPath("$.errorMessage").exists())
                .andExpect(jsonPath("$.errorDetail").exists());
    }

    @Test
    void testCheck_Error_ContentTooLarge() throws Exception {
        byte[] pngHeader = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        String base64Header = Base64.getEncoder().encodeToString(pngHeader);

        String requestBody = String.format("""
                {
                    "filename": "large.png",
                    "declaredContentType": "image/png",
                    "contentLength": 209715200,
                    "headerBytesBase64": "%s"
                }
                """, base64Header);

        mockMvc.perform(post("/api/uploadmime/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("CONTENT_TOO_LARGE"));
    }

    @Test
    void testCheck_Error_ExtensionNotAllowed() throws Exception {
        byte[] exeHeader = new byte[]{0x4D, 0x5A, (byte) 0x90, 0x00};
        String base64Header = Base64.getEncoder().encodeToString(exeHeader);

        String requestBody = String.format("""
                {
                    "filename": "program.exe",
                    "declaredContentType": "application/octet-stream",
                    "contentLength": 4096,
                    "headerBytesBase64": "%s"
                }
                """, base64Header);

        mockMvc.perform(post("/api/uploadmime/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("EXTENSION_NOT_ALLOWED"));
    }

    @Test
    void testCheck_Error_InvalidBase64() throws Exception {
        String requestBody = """
                {
                    "filename": "test.png",
                    "declaredContentType": "image/png",
                    "contentLength": 1024,
                    "headerBytesBase64": "not-valid-base64!!!"
                }
                """;

        mockMvc.perform(post("/api/uploadmime/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_PARAMETER"));
    }

    @Test
    void testGetPolicy() throws Exception {
        mockMvc.perform(get("/api/uploadmime/policy"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.policyVersion").value("1.0.0"))
                .andExpect(jsonPath("$.data.magicTableVersion").value("2024.01"))
                .andExpect(jsonPath("$.data.maxContentLengthBytes").value(104857600))
                .andExpect(jsonPath("$.data.maxChunkCount").value(50))
                .andExpect(jsonPath("$.data.maxProbeDepth").value(3))
                .andExpect(jsonPath("$.data.allowedExtensions").isArray());
    }

    @Test
    void testResponseStructure_Success() throws Exception {
        byte[] pdfHeader = new byte[]{0x25, 0x50, 0x44, 0x46};
        String base64Header = Base64.getEncoder().encodeToString(pdfHeader);

        String requestBody = String.format("""
                {
                    "filename": "doc.pdf",
                    "declaredContentType": "application/pdf",
                    "contentLength": 8192,
                    "headerBytesBase64": "%s"
                }
                """, base64Header);

        MvcResult result = mockMvc.perform(post("/api/uploadmime/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());

        assertTrue(json.has("success"));
        assertTrue(json.has("data"));
        assertTrue(json.get("success").asBoolean());

        JsonNode data = json.get("data");
        assertTrue(data.has("allowed"));
        assertTrue(data.has("policyVersion"));
        assertTrue(data.has("detectedMimeType"));
        assertTrue(data.has("declaredMimeType"));
        assertTrue(data.has("conflictStatus"));
    }

    @Test
    void testResponseStructure_Error() throws Exception {
        String requestBody = """
                {
                    "filename": "missing-header.png"
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/uploadmime/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());

        assertTrue(json.has("success"));
        assertTrue(json.has("errorCode"));
        assertTrue(json.has("errorMessage"));
        assertFalse(json.get("success").asBoolean());
    }

    @Test
    void testCheck_WithChunkSummaries() throws Exception {
        byte[] zipHeader = new byte[]{0x50, 0x4B, 0x03, 0x04};
        String base64Header = Base64.getEncoder().encodeToString(zipHeader);

        String requestBody = String.format("""
                {
                    "filename": "archive.zip",
                    "declaredContentType": "application/zip",
                    "contentLength": 4096,
                    "headerBytesBase64": "%s",
                    "chunkSummaries": [
                        {"index": 0, "chunkSize": 2048, "chunkDigest": "sha256-abc"},
                        {"index": 1, "chunkSize": 2048, "chunkDigest": "sha256-def"}
                    ]
                }
                """, base64Header);

        mockMvc.perform(post("/api/uploadmime/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allowed").value(true));
    }

    @Test
    void testCheck_Error_MissingRequiredFields() throws Exception {
        String requestBody = """
                {
                    "filename": "test.png"
                }
                """;

        mockMvc.perform(post("/api/uploadmime/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_PARAMETER"));
    }
}
