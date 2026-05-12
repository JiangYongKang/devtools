package com.devtools.semver.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.devtools.semver.SemVerCompareRequest;

import java.util.List;

@SpringBootTest
@AutoConfigureMockMvc
class SemVerControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testCompareSuccess() throws Exception {
        SemVerCompareRequest request = new SemVerCompareRequest(
                "1.0.0", "2.0.0", null, null, null, null
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/semver/compare")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.comparison").value(-1))
                .andExpect(jsonPath("$.data.equal").value(false))
                .andExpect(jsonPath("$.data.compatible").value(false));
    }

    @Test
    void testCompareWithPreRelease() throws Exception {
        SemVerCompareRequest request = new SemVerCompareRequest(
                "1.0.0-alpha.1", "1.0.0", null, null, null, null
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/semver/compare")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.comparison").value(-1));
    }

    @Test
    void testCompareEqual() throws Exception {
        SemVerCompareRequest request = new SemVerCompareRequest(
                "1.2.3", "1.2.3", null, null, null, null
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/semver/compare")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.comparison").value(0))
                .andExpect(jsonPath("$.data.equal").value(true))
                .andExpect(jsonPath("$.data.compatible").value(true));
    }

    @Test
    void testCompareErrorInvalidVersion() throws Exception {
        SemVerCompareRequest request = new SemVerCompareRequest(
                "invalid-version", "1.0.0", null, null, null, null
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/semver/compare")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_CORE_VERSION"))
                .andExpect(jsonPath("$.errorMessage").exists());
    }

    @Test
    void testCompareErrorLeadingZero() throws Exception {
        SemVerCompareRequest request = new SemVerCompareRequest(
                "1.01.0", "1.0.0", null, null, null, null
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/semver/compare")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_CORE_VERSION"));
    }

    @Test
    void testSortSuccess() throws Exception {
        List<String> versions = List.of("2.0.0", "1.0.0", "1.5.0");
        SemVerCompareRequest request = new SemVerCompareRequest(
                null, null, null, versions, null, null
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/semver/sort")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.sortedVersions[0]").value("1.0.0"))
                .andExpect(jsonPath("$.data.sortedVersions[1]").value("1.5.0"))
                .andExpect(jsonPath("$.data.sortedVersions[2]").value("2.0.0"));
    }

    @Test
    void testSortWithPreRelease() throws Exception {
        List<String> versions = List.of("1.0.0-beta", "1.0.0", "1.0.0-alpha");
        SemVerCompareRequest request = new SemVerCompareRequest(
                null, null, null, versions, null, null
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/semver/sort")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sortedVersions[0]").value("1.0.0-alpha"))
                .andExpect(jsonPath("$.data.sortedVersions[1]").value("1.0.0-beta"))
                .andExpect(jsonPath("$.data.sortedVersions[2]").value("1.0.0"));
    }

    @Test
    void testSortDescending() throws Exception {
        List<String> versions = List.of("1.0.0", "2.0.0", "1.5.0");
        SemVerCompareRequest request = new SemVerCompareRequest(
                null, null, null, versions, null, false
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/semver/sort")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sortedVersions[0]").value("2.0.0"))
                .andExpect(jsonPath("$.data.sortedVersions[1]").value("1.5.0"))
                .andExpect(jsonPath("$.data.sortedVersions[2]").value("1.0.0"));
    }

    @Test
    void testSortWithInvalidVersions() throws Exception {
        List<String> versions = List.of("1.0.0", "invalid", "2.0.0");
        SemVerCompareRequest request = new SemVerCompareRequest(
                null, null, null, versions, null, null
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/semver/sort")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.validCount").value(2))
                .andExpect(jsonPath("$.data.invalidCount").value(1))
                .andExpect(jsonPath("$.data.invalidVersions[0].index").value(1))
                .andExpect(jsonPath("$.data.invalidVersions[0].original").value("invalid"));
    }

    @Test
    void testSortEmptyList() throws Exception {
        List<String> versions = List.of();
        SemVerCompareRequest request = new SemVerCompareRequest(
                null, null, null, versions, null, null
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/semver/sort")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.validCount").value(0))
                .andExpect(jsonPath("$.data.invalidCount").value(0))
                .andExpect(jsonPath("$.data.sortedVersions").isEmpty());
    }

    @Test
    void testCompareBuildMetadataIgnored() throws Exception {
        SemVerCompareRequest request = new SemVerCompareRequest(
                "1.0.0+build.123", "1.0.0+build.456", null, null, null, null
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/semver/compare")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.equal").value(true))
                .andExpect(jsonPath("$.data.comparison").value(0));
    }
}
