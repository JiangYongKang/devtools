package com.devtools.cookieparse.test;

import com.devtools.cookieparse.*;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

public class CookieSecurityIntegrationTest {
    private final CookieSecurityService service = new CookieSecurityService();

    @Test
    public void testBatchAnalysisSuccess() {
        List<CookieSecurityService.CookieAnalysisRequest> requests = List.of(
            new CookieSecurityService.CookieAnalysisRequest(
                List.of("sessionId=abc123; Secure; HttpOnly; SameSite=Strict"),
                "ctx-1"
            )
        );

        CookieSecurityService.BatchCookieAnalysisResult result =
            service.analyzeBatch(requests, CookieSecurityService.CURRENT_POLICY_VERSION);

        assertEquals(CookieSecurityService.CURRENT_POLICY_VERSION, result.policyVersion());
        assertEquals(1, result.totalRequests());
        assertEquals(1, result.successCount());
        assertEquals(0, result.errorCount());
        assertEquals(1, result.results().size());
        assertEquals(RiskLevel.LOW, result.results().get(0).overallRisk());
    }

    @Test
    public void testBatchPartialFailure() {
        List<CookieSecurityService.CookieAnalysisRequest> requests = List.of(
            new CookieSecurityService.CookieAnalysisRequest(
                List.of("good=1; Secure; HttpOnly; SameSite=Strict"),
                "ctx-good"
            ),
            new CookieSecurityService.CookieAnalysisRequest(
                List.of("bad-syntax-no-equals"),
                "ctx-bad"
            )
        );

        CookieSecurityService.BatchCookieAnalysisResult result =
            service.analyzeBatch(requests, CookieSecurityService.CURRENT_POLICY_VERSION);

        assertEquals(2, result.totalRequests());
        assertEquals(1, result.successCount());
        assertEquals(1, result.errorCount());
        assertEquals(1, result.results().size());
        assertEquals(1, result.errors().size());
        assertEquals(1, result.errors().get(0).requestIndex());
        assertEquals(CookieParseErrorCode.SYNTAX_ERROR, result.errors().get(0).errorCode());
    }

    @Test
    public void testPolicyVersionMismatch() {
        List<CookieSecurityService.CookieAnalysisRequest> requests = List.of(
            new CookieSecurityService.CookieAnalysisRequest(List.of("test=1"), "ctx")
        );
        assertThrows(CookieParseException.class, () ->
            service.analyzeBatch(requests, "1.0.0")
        );
    }

    @Test
    public void testHighRiskCookieDetection() {
        List<CookieSecurityService.CookieAnalysisRequest> requests = List.of(
            new CookieSecurityService.CookieAnalysisRequest(
                List.of("insecure=oops; SameSite=None"),
                "ctx-risk"
            )
        );

        CookieSecurityService.BatchCookieAnalysisResult result =
            service.analyzeBatch(requests, CookieSecurityService.CURRENT_POLICY_VERSION);

        CookieSecurityService.SingleCookieAnalysisResult cookieResult = result.results().get(0);
        assertEquals(RiskLevel.CRITICAL, cookieResult.overallRisk());
        assertTrue(cookieResult.findings().stream()
            .anyMatch(f -> f.findingCode().equals("SAMESITE_NONE_WITHOUT_SECURE")));
    }

    @Test
    public void testStableSortingOfResults() {
        List<CookieSecurityService.CookieAnalysisRequest> requests = List.of(
            new CookieSecurityService.CookieAnalysisRequest(
                List.of("req0-cookie0=0, req0-cookie1=1"),
                "ctx0"
            ),
            new CookieSecurityService.CookieAnalysisRequest(
                List.of("req1-cookie0=0"),
                "ctx1"
            )
        );

        CookieSecurityService.BatchCookieAnalysisResult result =
            service.analyzeBatch(requests, CookieSecurityService.CURRENT_POLICY_VERSION);

        assertEquals(3, result.results().size());
        assertEquals(0, result.results().get(0).requestIndex());
        assertEquals(0, result.results().get(0).cookieIndex());
        assertEquals(0, result.results().get(1).requestIndex());
        assertEquals(1, result.results().get(1).cookieIndex());
        assertEquals(1, result.results().get(2).requestIndex());
        assertEquals(0, result.results().get(2).cookieIndex());
    }
}
