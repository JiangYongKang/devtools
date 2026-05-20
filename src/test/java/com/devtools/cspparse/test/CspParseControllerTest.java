package com.devtools.cspparse.test;

import com.devtools.cspparse.*;
import com.devtools.cspparse.dto.CspAnalyzeRequest;
import com.devtools.cspparse.dto.CspBatchAnalyzeRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(CspParseController.class)
public class CspParseControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private CspParseService parseService;

    @Test
    public void testAnalyzeEndpoint() throws Exception {
        CspAnalysisResult mockResult = new CspAnalysisResult.Builder()
                .policyVersion("CSP-3.0-LEVEL3")
                .confidence(0.95)
                .hasDefaultSrc(true)
                .hasNonce(true)
                .build();

        when(parseService.analyze(anyString(), anyString())).thenReturn(mockResult);

        CspAnalyzeRequest request = new CspAnalyzeRequest(
                "default-src 'self'; script-src 'nonce-abc123'",
                "ENFORCE"
        );

        mockMvc.perform(post("/api/csp/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.policyVersion").value("CSP-3.0-LEVEL3"))
                .andExpect(jsonPath("$.hasDefaultSrc").value(true))
                .andExpect(jsonPath("$.hasNonce").value(true));
    }

    @Test
    public void testAnalyzeEndpointWithHighRiskPolicy() throws Exception {
        CspAnalysisResult mockResult = new CspAnalysisResult.Builder()
                .policyVersion("CSP-3.0-LEVEL3")
                .confidence(0.95)
                .hasUnsafeInline(true)
                .hasUnsafeEval(true)
                .addIssue(new CspIssue(SeverityLevel.HIGH, "UNSAFE_INLINE_WITHOUT_NONCE_HASH",
                        "unsafe-inline used without nonce/hash", "script-src", "Add nonce"))
                .build();

        when(parseService.analyze(anyString(), anyString())).thenReturn(mockResult);

        CspAnalyzeRequest request = new CspAnalyzeRequest(
                "script-src 'unsafe-inline' 'unsafe-eval' *",
                "ENFORCE"
        );

        mockMvc.perform(post("/api/csp/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasUnsafeInline").value(true))
                .andExpect(jsonPath("$.hasUnsafeEval").value(true))
                .andExpect(jsonPath("$.issues[?(@.severity == 'HIGH')]").exists());
    }

    @Test
    public void testBatchAnalyzeEndpoint() throws Exception {
        CspAnalysisResult mockResult = new CspAnalysisResult.Builder()
                .policyVersion("CSP-3.0-LEVEL3")
                .confidence(0.95)
                .hasDefaultSrc(true)
                .build();

        when(parseService.analyze(anyString(), anyString())).thenReturn(mockResult);

        CspBatchAnalyzeRequest request = new CspBatchAnalyzeRequest();
        request.setPolicies(List.of(
                new CspAnalyzeRequest("default-src 'self'", "ENFORCE"),
                new CspAnalyzeRequest("script-src 'unsafe-inline'", "ENFORCE")
        ));
        request.setFailFast(false);

        mockMvc.perform(post("/api/csp/batch/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCount").value(2))
                .andExpect(jsonPath("$.successCount").value(2))
                .andExpect(jsonPath("$.results[0].success").value(true))
                .andExpect(jsonPath("$.results[1].success").value(true));
    }

    @Test
    public void testBatchAnalyzeWithPartialFailure() throws Exception {
        CspAnalysisResult mockResult = new CspAnalysisResult.Builder()
                .policyVersion("CSP-3.0-LEVEL3")
                .confidence(0.95)
                .hasDefaultSrc(true)
                .build();

        when(parseService.analyze(anyString(), anyString()))
                .thenReturn(mockResult)
                .thenThrow(new IllegalArgumentException("Policy cannot be empty"))
                .thenReturn(mockResult);

        CspBatchAnalyzeRequest request = new CspBatchAnalyzeRequest();
        request.setPolicies(List.of(
                new CspAnalyzeRequest("default-src 'self'", "ENFORCE"),
                new CspAnalyzeRequest("", "ENFORCE"),
                new CspAnalyzeRequest("script-src 'self'", "ENFORCE")
        ));
        request.setFailFast(false);

        mockMvc.perform(post("/api/csp/batch/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCount").value(3))
                .andExpect(jsonPath("$.successCount").value(2))
                .andExpect(jsonPath("$.failedCount").value(1));
    }

    @Test
    public void testHandleIllegalArgument() throws Exception {
        when(parseService.analyze(anyString(), anyString()))
                .thenThrow(new IllegalArgumentException("Policy cannot be empty"));

        CspAnalyzeRequest request = new CspAnalyzeRequest("", "ENFORCE");

        mockMvc.perform(post("/api/csp/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.message").value("Invalid input provided"))
                .andExpect(jsonPath("$.details").value("Policy cannot be empty"));
    }

    @Test
    public void testHandleGenericException() throws Exception {
        when(parseService.analyze(anyString(), anyString()))
                .thenThrow(new RuntimeException("Unexpected internal error"));

        CspAnalyzeRequest request = new CspAnalyzeRequest("default-src 'self'", "ENFORCE");

        mockMvc.perform(post("/api/csp/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.message").value("An unexpected error occurred"))
                .andExpect(jsonPath("$.details").value("Unexpected internal error"));
    }

    @Test
    public void testUnknownDirectiveInResponse() throws Exception {
        CspAnalysisResult mockResult = new CspAnalysisResult.Builder()
                .policyVersion("CSP-3.0-LEVEL3")
                .confidence(0.95)
                .hasDefaultSrc(true)
                .hasUnknownDirectives(true)
                .addIssue(new CspIssue(SeverityLevel.MEDIUM, "UNKNOWN_DIRECTIVE",
                        "Unknown directive", "future-directive", "Remove directive"))
                .build();

        when(parseService.analyze(anyString(), anyString())).thenReturn(mockResult);

        CspAnalyzeRequest request = new CspAnalyzeRequest(
                "default-src 'self'; future-directive 'none'",
                "ENFORCE"
        );

        mockMvc.perform(post("/api/csp/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasUnknownDirectives").value(true))
                .andExpect(jsonPath("$.issues[?(@.code == 'UNKNOWN_DIRECTIVE')]").exists());
    }
}
