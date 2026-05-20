package com.devtools.cookieparse;

import java.util.*;

public class CookieSecurityService {
    public static final String CURRENT_POLICY_VERSION = "2.0.0";
    public static final int MAX_COOKIES_PER_RESPONSE = 50;
    public static final int MAX_ATTRIBUTE_LENGTH = 256;
    public static final int MAX_BATCH_SIZE = 100;

    private final CookiePolicyConfig defaultPolicy;

    public CookieSecurityService() {
        this.defaultPolicy = new CookiePolicyConfig(
            CURRENT_POLICY_VERSION,
            MAX_COOKIES_PER_RESPONSE,
            MAX_ATTRIBUTE_LENGTH,
            MAX_BATCH_SIZE,
            Set.of(),
            Set.of(),
            true,
            true,
            SameSiteValue.LAX,
            true
        );
    }

    public BatchCookieAnalysisResult analyzeBatch(List<CookieAnalysisRequest> requests, String requestedPolicyVersion) {
        if (!CURRENT_POLICY_VERSION.equals(requestedPolicyVersion)) {
            throw new CookieParseException(
                CookieParseErrorCode.POLICY_VERSION_MISMATCH,
                -1,
                "Policy version mismatch: requested " + requestedPolicyVersion + ", current " + CURRENT_POLICY_VERSION
            );
        }

        if (requests.size() > defaultPolicy.maxBatchSize()) {
            throw new CookieParseException(
                CookieParseErrorCode.BATCH_LIMIT_EXCEEDED,
                -1,
                "Batch size exceeds limit: " + requests.size() + " > " + defaultPolicy.maxBatchSize()
            );
        }

        CookiePolicyConfig snapshot = createImmutableSnapshot(defaultPolicy);
        CookieHeaderParser parser = new CookieHeaderParser(snapshot);
        CookieRiskEvaluator evaluator = new CookieRiskEvaluator(snapshot);

        List<SingleCookieAnalysisResult> successResults = new ArrayList<>();
        List<BatchErrorEntry> errors = new ArrayList<>();

        for (int i = 0; i < requests.size(); i++) {
            CookieAnalysisRequest request = requests.get(i);
            try {
                List<ParsedCookie> cookies = parser.parseSetCookieHeaders(request.setCookieHeaders(), i);
                for (ParsedCookie cookie : cookies) {
                    List<CookieRiskFinding> findings = evaluator.evaluateCookie(cookie);
                    RiskLevel overallRisk = evaluator.aggregateRiskLevel(findings);
                    successResults.add(new SingleCookieAnalysisResult(
                        i,
                        cookie.originalIndex(),
                        cookie,
                        findings,
                        overallRisk
                    ));
                }
            } catch (CookieParseException e) {
                errors.add(new BatchErrorEntry(
                    i,
                    e.getErrorCode(),
                    e.getDetail()
                ));
            }
        }

        successResults.sort(Comparator.comparingInt(SingleCookieAnalysisResult::requestIndex)
            .thenComparingInt(SingleCookieAnalysisResult::cookieIndex));

        return new BatchCookieAnalysisResult(
            CURRENT_POLICY_VERSION,
            requests.size(),
            successResults.size(),
            errors.size(),
            successResults,
            errors
        );
    }

    private CookiePolicyConfig createImmutableSnapshot(CookiePolicyConfig config) {
        return new CookiePolicyConfig(
            config.policyVersion(),
            config.maxCookiesPerResponse(),
            config.maxAttributeLength(),
            config.maxBatchSize(),
            Set.copyOf(config.allowedDomains()),
            Set.copyOf(config.allowedPaths()),
            config.requireSecure(),
            config.requireHttpOnly(),
            config.defaultSameSite(),
            config.enablePartitionedCheck()
        );
    }

    public record CookieAnalysisRequest(
        List<String> setCookieHeaders,
        String contextId
    ) {}

    public record SingleCookieAnalysisResult(
        int requestIndex,
        int cookieIndex,
        ParsedCookie parsedCookie,
        List<CookieRiskFinding> findings,
        RiskLevel overallRisk
    ) {}

    public record BatchErrorEntry(
        int requestIndex,
        CookieParseErrorCode errorCode,
        String errorMessage
    ) {}

    public record BatchCookieAnalysisResult(
        String policyVersion,
        int totalRequests,
        int successCount,
        int errorCount,
        List<SingleCookieAnalysisResult> results,
        List<BatchErrorEntry> errors
    ) {}
}
