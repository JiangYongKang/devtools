package com.devtools.cookieparse.test;

import com.devtools.cookieparse.*;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

public class CookieRiskEvaluatorTest {
    private final CookiePolicyConfig config = new CookiePolicyConfig(
        "2.0.0", 50, 256, 100, Set.of(), Set.of(), true, true, SameSiteValue.LAX, true
    );

    @Test
    public void testSecureFlagMissing() {
        CookieRiskEvaluator evaluator = new CookieRiskEvaluator(config);
        ParsedCookie cookie = new ParsedCookie(
            "test", "val", false, true, SameSiteValue.LAX,
            null, null, null, null, false, List.of(), List.of(), 0
        );
        List<CookieRiskFinding> findings = evaluator.evaluateCookie(cookie);
        assertTrue(findings.stream().anyMatch(f -> f.findingCode().equals("SECURE_FLAG_MISSING")));
        assertEquals(RiskLevel.HIGH, evaluator.aggregateRiskLevel(findings));
    }

    @Test
    public void testHttpOnlyFlagMissing() {
        CookieRiskEvaluator evaluator = new CookieRiskEvaluator(config);
        ParsedCookie cookie = new ParsedCookie(
            "test", "val", true, false, SameSiteValue.LAX,
            null, null, null, null, false, List.of(), List.of(), 0
        );
        List<CookieRiskFinding> findings = evaluator.evaluateCookie(cookie);
        assertTrue(findings.stream().anyMatch(f -> f.findingCode().equals("HTTPONLY_FLAG_MISSING")));
    }

    @Test
    public void testSameSiteNoneWithoutSecure() {
        CookieRiskEvaluator evaluator = new CookieRiskEvaluator(config);
        ParsedCookie cookie = new ParsedCookie(
            "test", "val", false, true, SameSiteValue.NONE,
            null, null, null, null, false, List.of(), List.of(), 0
        );
        List<CookieRiskFinding> findings = evaluator.evaluateCookie(cookie);
        assertTrue(findings.stream().anyMatch(f -> f.findingCode().equals("SAMESITE_NONE_WITHOUT_SECURE")));
        assertEquals(RiskLevel.CRITICAL, evaluator.aggregateRiskLevel(findings));
    }

    @Test
    public void testDomainTooWide() {
        CookieRiskEvaluator evaluator = new CookieRiskEvaluator(config);
        ParsedCookie cookie = new ParsedCookie(
            "test", "val", true, true, SameSiteValue.LAX,
            ".example.com", null, null, null, false, List.of(), List.of(), 0
        );
        List<CookieRiskFinding> findings = evaluator.evaluateCookie(cookie);
        assertTrue(findings.stream().anyMatch(f -> f.findingCode().equals("DOMAIN_TOO_WIDE")));
    }

    @Test
    public void testPathTooWide() {
        CookieRiskEvaluator evaluator = new CookieRiskEvaluator(config);
        ParsedCookie cookie = new ParsedCookie(
            "test", "val", true, true, SameSiteValue.LAX,
            null, "/", null, null, false, List.of(), List.of(), 0
        );
        List<CookieRiskFinding> findings = evaluator.evaluateCookie(cookie);
        assertTrue(findings.stream().anyMatch(f -> f.findingCode().equals("PATH_TOO_WIDE")));
    }

    @Test
    public void testUnmodeledAttributesFinding() {
        CookieRiskEvaluator evaluator = new CookieRiskEvaluator(config);
        List<CookieAttribute> unmodeled = List.of(new CookieAttribute("custom", "value", false, 0));
        ParsedCookie cookie = new ParsedCookie(
            "test", "val", true, true, SameSiteValue.LAX,
            null, null, null, null, false, unmodeled, List.of(), 0
        );
        List<CookieRiskFinding> findings = evaluator.evaluateCookie(cookie);
        assertTrue(findings.stream().anyMatch(f -> f.findingCode().equals("UNMODELED_ATTRIBUTES")));
    }

    @Test
    public void testPerfectCookie() {
        CookieRiskEvaluator evaluator = new CookieRiskEvaluator(config);
        ParsedCookie cookie = new ParsedCookie(
            "test", "val", true, true, SameSiteValue.STRICT,
            "sub.example.com", "/app", Instant.now().plusSeconds(3600), null,
            false, List.of(), List.of(), 0
        );
        List<CookieRiskFinding> findings = evaluator.evaluateCookie(cookie);
        assertEquals(RiskLevel.SAFE, evaluator.aggregateRiskLevel(findings));
    }
}
