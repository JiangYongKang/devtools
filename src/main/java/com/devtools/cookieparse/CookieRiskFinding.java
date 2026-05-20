package com.devtools.cookieparse;

public record CookieRiskFinding(
    String cookieName,
    RiskLevel riskLevel,
    String findingCode,
    String description,
    String remediationAdvice
) {}
