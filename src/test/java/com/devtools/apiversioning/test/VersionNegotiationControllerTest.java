package com.devtools.apiversioning.test;

import com.devtools.apiversioning.VersionNegotiationController;
import com.devtools.apiversioning.VersionNegotiationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(VersionNegotiationController.class)
@Import(VersionNegotiationService.class)
class VersionNegotiationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testNegotiateDefaultVersion() throws Exception {
        mockMvc.perform(get("/api/versioning/negotiate"))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-API-Version"))
                .andExpect(header().exists("X-API-Matrix-ID"))
                .andExpect(jsonPath("$.effectiveVersion").exists())
                .andExpect(jsonPath("$.matrix.defaultVersion").exists())
                .andExpect(jsonPath("$.status").value("active"));
    }

    @Test
    void testNegotiateWithHeaderVersion() throws Exception {
        mockMvc.perform(get("/api/versioning/negotiate")
                        .header("X-API-Version", "2.2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestedVersion").value("2.2"))
                .andExpect(jsonPath("$.effectiveVersion").value("2.2"));
    }

    @Test
    void testNegotiateWithQueryParamVersion() throws Exception {
        mockMvc.perform(get("/api/versioning/negotiate")
                        .param("api-version", "2.1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestedVersion").value("2.1"))
                .andExpect(jsonPath("$.effectiveVersion").value("2.1"));
    }

    @Test
    void testNegotiateWithDeprecatedVersion() throws Exception {
        mockMvc.perform(get("/api/versioning/negotiate")
                        .header("X-API-Version", "1.1"))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Deprecation-Warning"))
                .andExpect(jsonPath("$.statusCode").value("deprecated-warning"))
                .andExpect(jsonPath("$.warnings").isArray())
                .andExpect(jsonPath("$.deprecation.migrationGuideUrl").exists());
    }

    @Test
    void testNegotiateWithRejectedVersion() throws Exception {
        mockMvc.perform(get("/api/versioning/negotiate")
                        .header("X-API-Version", "1.0"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("version-rejected"));
    }

    @Test
    void testNegotiateWithInvalidVersionFormat() throws Exception {
        mockMvc.perform(get("/api/versioning/negotiate")
                        .header("X-API-Version", "invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("invalid-version-format"));
    }

    @Test
    void testMutuallyExclusiveParams() throws Exception {
        mockMvc.perform(get("/api/versioning/negotiate")
                        .header("X-API-Version", "2.0")
                        .param("api-version", "2.0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("mutually-exclusive-params"));
    }

    @Test
    void testGetMatrixEndpoint() throws Exception {
        mockMvc.perform(get("/api/versioning/matrix"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.defaultVersion").exists())
                .andExpect(jsonPath("$.activeVersions").isArray())
                .andExpect(jsonPath("$.deprecatedVersions").isArray())
                .andExpect(jsonPath("$.rejectedVersions").isArray());
    }

    @Test
    void testVersionNotFound() throws Exception {
        mockMvc.perform(get("/api/versioning/negotiate")
                        .header("X-API-Version", "99.99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("version-not-supported"));
    }

    @Test
    void testPreviewChannelVersion() throws Exception {
        mockMvc.perform(get("/api/versioning/negotiate")
                        .header("X-API-Version", "3.0-beta"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestedVersion").value("3.0-beta"))
                .andExpect(jsonPath("$.effectiveVersion").value("3.0-beta"));
    }
}
