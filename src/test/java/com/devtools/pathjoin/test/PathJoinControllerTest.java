package com.devtools.pathjoin.test;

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
class PathJoinControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testJoinSuccessUrl() throws Exception {
        List<String> segments = List.of("https://example.com", "api", "v1", "users");
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of("segments", segments, "mode", "URL")
        );

        MvcResult result = mockMvc.perform(post("/api/pathjoin/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.errorCode").doesNotExist())
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(responseBody);

        assertTrue(json.get("success").asBoolean());
        assertTrue(json.get("errorCode") == null || json.get("errorCode").isNull());
        assertTrue(json.get("data").get("result").asText().contains("https://example.com/api/v1/users"));
        assertTrue(json.get("data").get("mode").asText().equals("URL"));
        assertTrue(json.get("data").get("segmentCount").asInt() == 4);
    }

    @Test
    void testJoinSuccessFilePosix() throws Exception {
        List<String> segments = List.of("/home", "user", "documents");
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of("segments", segments, "mode", "FILE_POSIX")
        );

        mockMvc.perform(post("/api/pathjoin/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.result").value("/home/user/documents"));
    }

    @Test
    void testJoinSuccessWithOptions() throws Exception {
        List<String> segments = List.of("https://old.com/base", "https://new.com/new", "path");
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of(
                        "segments", segments,
                        "mode", "URL",
                        "allowAbsoluteOverride", true,
                        "rejectDotDot", true,
                        "preserveTrailingSlash", false,
                        "encodingPolicy", "PRESERVE"
                )
        );

        MvcResult result = mockMvc.perform(post("/api/pathjoin/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        assertTrue(json.get("success").asBoolean());
        assertTrue(json.get("data").get("hadAbsoluteOverride").asBoolean());
    }

    @Test
    void testJoinEmptySegments() throws Exception {
        List<String> segments = List.of();
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of("segments", segments)
        );

        MvcResult result = mockMvc.perform(post("/api/pathjoin/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        assertTrue(json.get("success").asBoolean());
        assertTrue(json.get("data").get("segmentCount").asInt() == 0);
        assertTrue(json.get("data").get("result").asText().isEmpty());
    }

    @Test
    void testJoinNullSegmentsError() throws Exception {
        String requestBody = """
                {
                    "segments": null
                }
                """;

        mockMvc.perform(post("/api/pathjoin/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testJoinPathTraversalError() throws Exception {
        List<String> segments = List.of("/base", "..", "etc");
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of(
                        "segments", segments,
                        "mode", "URL",
                        "rejectDotDot", true
                )
        );

        mockMvc.perform(post("/api/pathjoin/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("PATH_TRAVERSAL"))
                .andExpect(jsonPath("$.segmentIndex").value(1));
    }

    @Test
    void testJoinInvalidSchemeError() throws Exception {
        List<String> segments = List.of("javascript:alert(1)", "test");
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of("segments", segments, "mode", "URL")
        );

        mockMvc.perform(post("/api/pathjoin/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_SCHEME"));
    }

    @Test
    void testJoinTooManySegmentsError() throws Exception {
        List<String> segments = java.util.stream.Stream.generate(() -> "a")
                .limit(51)
                .toList();
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of("segments", segments)
        );

        mockMvc.perform(post("/api/pathjoin/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("TOO_MANY_SEGMENTS"));
    }

    @Test
    void testResponseStructureSuccess() throws Exception {
        List<String> segments = List.of("https://example.com", "path");
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of("segments", segments)
        );

        MvcResult result = mockMvc.perform(post("/api/pathjoin/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());

        assertTrue(json.has("success"));
        assertTrue(json.has("data"));
        assertTrue(json.get("success").asBoolean());

        JsonNode data = json.get("data");
        assertTrue(data.has("result"));
        assertTrue(data.has("mode"));
        assertTrue(data.has("hadAbsoluteOverride"));
        assertTrue(data.has("hadTrailingSlash"));
        assertTrue(data.has("segmentCount"));
        assertTrue(data.has("resultLength"));
    }

    @Test
    void testResponseStructureError() throws Exception {
        List<String> segments = List.of("javascript:test", "x");
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of("segments", segments, "mode", "URL")
        );

        MvcResult result = mockMvc.perform(post("/api/pathjoin/join")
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
    void testJoinWindowsFile() throws Exception {
        List<String> segments = List.of("C:\\", "Users", "Public");
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of("segments", segments, "mode", "FILE_WINDOWS")
        );

        mockMvc.perform(post("/api/pathjoin/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.result").value("C:\\Users\\Public"));
    }

    @Test
    void testJoinWithTrailingSlashPreserved() throws Exception {
        List<String> segments = List.of("https://example.com/", "api/", "v1/");
        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of(
                        "segments", segments,
                        "mode", "URL",
                        "preserveTrailingSlash", true
                )
        );

        mockMvc.perform(post("/api/pathjoin/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.hadTrailingSlash").value(true))
                .andExpect(jsonPath("$.data.result").value("https://example.com/api/v1/"));
    }
}
