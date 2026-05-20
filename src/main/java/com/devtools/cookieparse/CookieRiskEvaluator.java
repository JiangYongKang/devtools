package com.devtools.cookieparse;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public class CookieRiskEvaluator {
    private final CookiePolicyConfig policyConfig;

    public CookieRiskEvaluator(CookiePolicyConfig policyConfig) {
        this.policyConfig = policyConfig;
    }

    public List<CookieRiskFinding> evaluateCookie(ParsedCookie cookie) {
        List<CookieRiskFinding> findings = new ArrayList<>();

        if (!cookie.secure() && policyConfig.requireSecure()) {
            findings.add(new CookieRiskFinding(
                cookie.name(),
                RiskLevel.HIGH,
                "SECURE_FLAG_MISSING",
                "Cookie missing Secure flag - vulnerable to MITM attacks",
                "Add the Secure attribute to ensure cookie is only sent over HTTPS"
            ));
        }

        if (!cookie.httpOnly() && policyConfig.requireHttpOnly()) {
            findings.add(new CookieRiskFinding(
                cookie.name(),
                RiskLevel.HIGH,
                "HTTPONLY_FLAG_MISSING",
                "Cookie missing HttpOnly flag - vulnerable to XSS theft",
                "Add the HttpOnly attribute to prevent client-side script access"
            ));
        }

        SameSiteValue effectiveSameSite = cookie.sameSite() == SameSiteValue.NOT_SPECIFIED
            ? policyConfig.defaultSameSite()
            : cookie.sameSite();

        if (effectiveSameSite == SameSiteValue.NONE) {
            findings.add(new CookieRiskFinding(
                cookie.name(),
                RiskLevel.MEDIUM,
                "SAMESITE_NONE",
                "Cookie uses SameSite=None - allows cross-site access",
                "Consider using SameSite=Lax or Strict unless cross-site access is required"
            ));
        } else if (effectiveSameSite == SameSiteValue.NOT_SPECIFIED) {
            findings.add(new CookieRiskFinding(
                cookie.name(),
                RiskLevel.MEDIUM,
                "SAMESITE_NOT_SPECIFIED",
                "Cookie SameSite attribute not specified - browser defaults may vary",
                "Explicitly set SameSite=Lax, Strict, or None as appropriate"
            ));
        }

        if (effectiveSameSite == SameSiteValue.NONE && !cookie.secure()) {
            findings.add(new CookieRiskFinding(
                cookie.name(),
                RiskLevel.CRITICAL,
                "SAMESITE_NONE_WITHOUT_SECURE",
                "SameSite=None requires Secure flag - cookie may be rejected by browsers",
                "Add the Secure attribute when using SameSite=None"
            ));
        }

        if (cookie.domain() != null && isDomainTooWide(cookie.domain())) {
            findings.add(new CookieRiskFinding(
                cookie.name(),
                RiskLevel.MEDIUM,
                "DOMAIN_TOO_WIDE",
                "Cookie domain scope is overly broad: " + cookie.domain(),
                "Use a more specific domain or omit the Domain attribute for host-only cookies"
            ));
        }

        if (cookie.path() == null || cookie.path().equals("/")) {
            findings.add(new CookieRiskFinding(
                cookie.name(),
                RiskLevel.LOW,
                "PATH_TOO_WIDE",
                "Cookie path is at root scope - accessible by all paths",
                "Use a more specific Path attribute to limit cookie scope"
            ));
        }

        if (cookie.expires() != null && cookie.expires().isAfter(Instant.now().plusSeconds(365L * 24 * 60 * 60))) {
            findings.add(new CookieRiskFinding(
                cookie.name(),
                RiskLevel.LOW,
                "EXPIRES_TOO_FAR",
                "Cookie expires more than 1 year in the future",
                "Consider shorter expiration for session cookies or use Max-Age"
            ));
        }

        if (cookie.maxAge() != null && cookie.maxAge() > 365L * 24 * 60 * 60) {
            findings.add(new CookieRiskFinding(
                cookie.name(),
                RiskLevel.LOW,
                "MAXAGE_TOO_LARGE",
                "Cookie Max-Age exceeds 1 year: " + cookie.maxAge() + " seconds",
                "Consider shorter Max-Age for better security hygiene"
            ));
        }

        if (!cookie.unmodeledAttributes().isEmpty()) {
            findings.add(new CookieRiskFinding(
                cookie.name(),
                RiskLevel.LOW,
                "UNMODELED_ATTRIBUTES",
                "Cookie has unrecognized attributes: " + formatUnmodeledAttributes(cookie),
                "Review unrecognized attributes for potential security implications"
            ));
        }

        if (policyConfig.enablePartitionedCheck() && cookie.sameSite() == SameSiteValue.NONE && !cookie.partitioned()) {
            findings.add(new CookieRiskFinding(
                cookie.name(),
                RiskLevel.MEDIUM,
                "THIRD_PARTY_WITHOUT_PARTITIONED",
                "Third-party cookie without Partitioned attribute - may be blocked by CHIPS",
                "Add Partitioned attribute for third-party cookies if needed"
            ));
        }

        return findings;
    }

    public RiskLevel aggregateRiskLevel(List<CookieRiskFinding> findings) {
        RiskLevel max = RiskLevel.SAFE;
        for (CookieRiskFinding finding : findings) {
            if (finding.riskLevel().compareTo(max) > 0) {
                max = finding.riskLevel();
            }
        }
        return max;
    }

    private boolean isDomainTooWide(String domain) {
        int dotCount = 0;
        for (int i = 0; i < domain.length(); i++) {
            if (domain.charAt(i) == '.') dotCount++;
        }
        return domain.startsWith(".") ? dotCount <= 2 : dotCount <= 1;
    }

    private String formatUnmodeledAttributes(ParsedCookie cookie) {
        StringBuilder sb = new StringBuilder();
        for (CookieAttribute attr : cookie.unmodeledAttributes()) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(attr.name());
            if (attr.value() != null) {
                sb.append("=").append(attr.value());
            }
        }
        return sb.toString();
    }
}
