package com.devtools.cspparse.test;

import com.devtools.cspparse.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class CspParseServiceTest {

    private final CspParseService service = new CspParseService();

    @Test
    public void testBasicPolicyParsing() {
        String policy = "default-src 'self'; script-src https://trusted.com";
        CspAnalysisResult result = service.analyze(policy, "ENFORCE");

        assertNotNull(result);
        assertEquals("CSP-3.0-LEVEL3", result.getPolicyVersion());
        assertTrue(result.isHasDefaultSrc());
        assertFalse(result.isHasUnknownDirectives());
    }

    @Test
    public void testUnsafeInlineWithoutNonce() {
        String policy = "script-src 'unsafe-inline' https://example.com";
        CspAnalysisResult result = service.analyze(policy, "ENFORCE");

        assertTrue(result.isHasUnsafeInline());
        assertFalse(result.isHasNonce());
        assertFalse(result.isHasHash());

        List<CspIssue> highIssues = result.getIssues().stream()
                .filter(i -> i.getSeverity() == SeverityLevel.HIGH)
                .toList();
        assertFalse(highIssues.isEmpty());
        assertTrue(highIssues.stream()
                .anyMatch(i -> "UNSAFE_INLINE_WITHOUT_NONCE_HASH".equals(i.getCode())));
    }

    @Test
    public void testUnsafeEvalDetection() {
        String policy = "script-src 'unsafe-eval' 'self'";
        CspAnalysisResult result = service.analyze(policy, "ENFORCE");

        assertTrue(result.isHasUnsafeEval());
        assertTrue(result.getIssues().stream()
                .anyMatch(i -> "UNSAFE_EVAL_PRESENT".equals(i.getCode())));
    }

    @Test
    public void testNonceRecognition() {
        String policy = "script-src 'nonce-abc123' 'strict-dynamic'";
        CspAnalysisResult result = service.analyze(policy, "ENFORCE");

        assertTrue(result.isHasNonce());
        assertTrue(result.isHasStrictDynamic());
        assertFalse(result.getIssues().stream()
                .anyMatch(i -> "STRICT_DYNAMIC_WITHOUT_TRUST".equals(i.getCode())));
    }

    @Test
    public void testHashRecognition() {
        String policy = "script-src 'sha256-abcdef123456'";
        CspAnalysisResult result = service.analyze(policy, "ENFORCE");

        assertTrue(result.isHasHash());
    }

    @Test
    public void testUnknownDirectiveDetection() {
        String policy = "default-src 'self'; unknown-directive 'none'";
        CspAnalysisResult result = service.analyze(policy, "ENFORCE");

        assertTrue(result.isHasUnknownDirectives());
        assertTrue(result.getIssues().stream()
                .anyMatch(i -> "UNKNOWN_DIRECTIVE".equals(i.getCode())));
    }

    @Test
    public void testReportUriExtraction() {
        String policy = "default-src 'self'; report-uri https://report.example.com/csp";
        CspAnalysisResult result = service.analyze(policy, "REPORT_ONLY");

        assertFalse(result.getReportUris().isEmpty());
        assertTrue(result.getReportUris().get(0).contains("https://report.example.com/csp"));
    }

    @Test
    public void testStrictDynamicWithoutTrust() {
        String policy = "script-src 'strict-dynamic' https://example.com";
        CspAnalysisResult result = service.analyze(policy, "ENFORCE");

        assertTrue(result.isHasStrictDynamic());
        assertFalse(result.isHasNonce());
        assertFalse(result.isHasHash());
        assertTrue(result.getIssues().stream()
                .anyMatch(i -> "STRICT_DYNAMIC_WITHOUT_TRUST".equals(i.getCode())));
    }

    @Test
    public void testNoneWithOtherSources() {
        String policy = "default-src 'none' 'self'";
        CspAnalysisResult result = service.analyze(policy, "ENFORCE");

        assertTrue(result.getIssues().stream()
                .anyMatch(i -> "NONE_WITH_OTHER_SOURCES".equals(i.getCode())));
    }

    @Test
    public void testMissingDefaultSrc() {
        String policy = "script-src 'self'; style-src 'self'";
        CspAnalysisResult result = service.analyze(policy, "ENFORCE");

        assertFalse(result.isHasDefaultSrc());
        assertTrue(result.getIssues().stream()
                .anyMatch(i -> "MISSING_DEFAULT_SRC".equals(i.getCode())));
    }

    @Test
    public void testEmptyPolicyThrowsException() {
        assertThrows(IllegalArgumentException.class, () -> {
            service.analyze("", "ENFORCE");
        });
    }

    @Test
    public void testReportOnlyWithoutReporting() {
        String policy = "default-src 'self'";
        CspAnalysisResult result = service.analyze(policy, "REPORT_ONLY");

        assertTrue(result.getIssues().stream()
                .anyMatch(i -> "REPORT_ONLY_WITHOUT_REPORTING".equals(i.getCode())));
    }

    @Test
    public void testDualReportingConfiguration() {
        String policy = "default-src 'self'; report-uri /csp-report; report-to default";
        CspAnalysisResult result = service.analyze(policy, "ENFORCE");

        assertTrue(result.getIssues().stream()
                .anyMatch(i -> "DUAL_REPORTING_CONFIG".equals(i.getCode())));
    }
}
