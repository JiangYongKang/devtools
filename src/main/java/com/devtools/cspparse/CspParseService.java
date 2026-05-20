package com.devtools.cspparse;

import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class CspParseService {

    public static final int MAX_DIRECTIVES = 50;
    public static final int MAX_SOURCE_LENGTH = 2048;
    public static final int MAX_POLICY_LENGTH = 65536;
    public static final int MAX_BATCH_SIZE = 1000;
    public static final String POLICY_VERSION = "CSP-3.0-LEVEL3";

    private static final Pattern DIRECTIVE_PATTERN = Pattern.compile("([^\\s;]+)(?:\\s+([^;]*))?");
    private static final Pattern SOURCE_PATTERN = Pattern.compile("'[^']+'|\\S+");

    public CspAnalysisResult analyze(String policyText, String policyTypeStr) {
        if (policyText == null || policyText.isEmpty()) {
            throw new IllegalArgumentException("Policy cannot be empty");
        }
        if (policyText.length() > MAX_POLICY_LENGTH) {
            throw new IllegalArgumentException("Policy exceeds maximum length of " + MAX_POLICY_LENGTH);
        }

        CspPolicy.PolicyType policyType = "REPORT_ONLY".equalsIgnoreCase(policyTypeStr)
                ? CspPolicy.PolicyType.REPORT_ONLY
                : CspPolicy.PolicyType.ENFORCE;

        CspPolicy policy = parsePolicy(policyText, policyType);
        List<CspIssue> issues = detectIssues(policy);

        CspAnalysisResult.Builder builder = new CspAnalysisResult.Builder()
                .policyVersion(POLICY_VERSION)
                .confidence(0.95)
                .policy(policy)
                .addAllIssues(issues)
                .addAllReportUris(policy.getReportUris())
                .addAllReportToEndpoints(policy.getReportToEndpoints())
                .hasDefaultSrc(policy.hasDefaultSrc())
                .hasUnknownDirectives(policy.hasUnknownDirectives());

        boolean hasUnsafeInline = false;
        boolean hasUnsafeEval = false;
        boolean hasStrictDynamic = false;
        boolean hasNonce = false;
        boolean hasHash = false;

        for (CspDirective directive : policy.getDirectives()) {
            builder.addNormalizedDirective(directive.getNormalizedDirective());
            if (directive.hasUnsafeInline()) hasUnsafeInline = true;
            if (directive.hasUnsafeEval()) hasUnsafeEval = true;
            if (directive.hasStrictDynamic()) hasStrictDynamic = true;
            if (directive.hasNonce()) hasNonce = true;
            if (directive.hasHash()) hasHash = true;
        }

        builder.hasUnsafeInline(hasUnsafeInline)
                .hasUnsafeEval(hasUnsafeEval)
                .hasStrictDynamic(hasStrictDynamic)
                .hasNonce(hasNonce)
                .hasHash(hasHash);

        return builder.build();
    }

    private CspPolicy parsePolicy(String policyText, CspPolicy.PolicyType policyType) {
        CspPolicy policy = new CspPolicy(policyText, policyType);
        Matcher directiveMatcher = DIRECTIVE_PATTERN.matcher(policyText);

        while (directiveMatcher.find()) {
            String directiveName = directiveMatcher.group(1).trim();
            String sourcesStr = directiveMatcher.group(2);

            if (directiveName.isEmpty()) continue;

            CspDirectiveType type = CspDirectiveType.fromString(directiveName);
            CspDirective directive = new CspDirective(type, directiveName);

            if (sourcesStr != null && !sourcesStr.isEmpty()) {
                Matcher sourceMatcher = SOURCE_PATTERN.matcher(sourcesStr);
                while (sourceMatcher.find()) {
                    String sourceStr = sourceMatcher.group().trim();
                    if (sourceStr.length() > MAX_SOURCE_LENGTH) {
                        throw new IllegalArgumentException("Source exceeds maximum length of " + MAX_SOURCE_LENGTH);
                    }
                    CspSource source = CspSource.parse(sourceStr);
                    directive.addSource(source);
                }
            }

            policy.addDirective(directive);
        }

        if (policy.getDirectiveCount() > MAX_DIRECTIVES) {
            throw new IllegalArgumentException("Policy exceeds maximum directives of " + MAX_DIRECTIVES);
        }

        return policy;
    }

    private List<CspIssue> detectIssues(CspPolicy policy) {
        List<CspIssue> issues = new ArrayList<>();

        checkDuplicateDirectives(policy, issues);
        checkMissingDefaultSrc(policy, issues);
        checkUnsafeInline(policy, issues);
        checkUnsafeEval(policy, issues);
        checkStrictDynamicWithoutNonceHash(policy, issues);
        checkMutuallyExclusiveSources(policy, issues);
        checkUnknownDirectives(policy, issues);
        checkReportingConfiguration(policy, issues);

        return issues;
    }

    private void checkDuplicateDirectives(CspPolicy policy, List<CspIssue> issues) {
        Set<String> seen = new HashSet<>();
        for (CspDirective directive : policy.getDirectives()) {
            String name = directive.getType().getDirectiveName();
            if (seen.contains(name) && !"unknown".equals(name)) {
                issues.add(new CspIssue(
                        SeverityLevel.MEDIUM,
                        "DUPLICATE_DIRECTIVE",
                        "Duplicate directive found: " + name,
                        name,
                        "Remove duplicate directives, keep the most restrictive one"
                ));
            }
            seen.add(name);
        }
    }

    private void checkMissingDefaultSrc(CspPolicy policy, List<CspIssue> issues) {
        if (!policy.hasDefaultSrc()) {
            issues.add(new CspIssue(
                    SeverityLevel.LOW,
                    "MISSING_DEFAULT_SRC",
                    "default-src directive is missing",
                    "default-src",
                    "Add default-src directive as fallback for fetch directives"
            ));
        }
    }

    private void checkUnsafeInline(CspPolicy policy, List<CspIssue> issues) {
        CspDirective scriptSrc = policy.getDirective(CspDirectiveType.SCRIPT_SRC);
        if (scriptSrc != null && scriptSrc.hasUnsafeInline()) {
            if (!scriptSrc.hasNonce() && !scriptSrc.hasHash()) {
                issues.add(new CspIssue(
                        SeverityLevel.HIGH,
                        "UNSAFE_INLINE_WITHOUT_NONCE_HASH",
                        "unsafe-inline used in script-src without nonce or hash",
                        "script-src",
                        "Replace unsafe-inline with nonce or hash-based allowlist"
                ));
            } else {
                issues.add(new CspIssue(
                        SeverityLevel.LOW,
                        "UNSAFE_INLINE_WITH_NONCE_HASH",
                        "unsafe-inline will be ignored when nonce/hash present",
                        "script-src",
                        "Remove unnecessary unsafe-inline when using nonce/hash"
                ));
            }
        }
    }

    private void checkUnsafeEval(CspPolicy policy, List<CspIssue> issues) {
        CspDirective scriptSrc = policy.getDirective(CspDirectiveType.SCRIPT_SRC);
        if (scriptSrc != null && scriptSrc.hasUnsafeEval()) {
            issues.add(new CspIssue(
                    SeverityLevel.HIGH,
                    "UNSAFE_EVAL_PRESENT",
                    "unsafe-eval allows arbitrary code execution",
                    "script-src",
                    "Remove unsafe-eval and refactor code to avoid eval()"
            ));
        }
    }

    private void checkStrictDynamicWithoutNonceHash(CspPolicy policy, List<CspIssue> issues) {
        CspDirective scriptSrc = policy.getDirective(CspDirectiveType.SCRIPT_SRC);
        if (scriptSrc != null && scriptSrc.hasStrictDynamic()) {
            if (!scriptSrc.hasNonce() && !scriptSrc.hasHash()) {
                issues.add(new CspIssue(
                        SeverityLevel.MEDIUM,
                        "STRICT_DYNAMIC_WITHOUT_TRUST",
                        "strict-dynamic used without nonce or hash",
                        "script-src",
                        "Add nonce or hash to bootstrap trusted scripts"
                ));
            }
            if (scriptSrc.hasSelf() || scriptSrc.getSources().stream()
                    .anyMatch(s -> s.getSourceType() == CspSource.SourceType.HOST)) {
                issues.add(new CspIssue(
                        SeverityLevel.INFO,
                        "SOURCES_IGNORED_WITH_STRICT_DYNAMIC",
                        "Host/scheme sources are ignored with strict-dynamic in CSP3",
                        "script-src",
                        "Remove unnecessary host sources when using strict-dynamic"
                ));
            }
        }
    }

    private void checkMutuallyExclusiveSources(CspPolicy policy, List<CspIssue> issues) {
        for (CspDirective directive : policy.getDirectives()) {
            if (directive.hasNone() && directive.getSources().size() > 1) {
                issues.add(new CspIssue(
                        SeverityLevel.MEDIUM,
                        "NONE_WITH_OTHER_SOURCES",
                        "'none' should be used alone in directive: " + directive.getType().getDirectiveName(),
                        directive.getType().getDirectiveName(),
                        "Remove all other sources when using 'none'"
                ));
            }
        }
    }

    private void checkUnknownDirectives(CspPolicy policy, List<CspIssue> issues) {
        for (String unknown : policy.getUnknownDirectives()) {
            issues.add(new CspIssue(
                    SeverityLevel.MEDIUM,
                    "UNKNOWN_DIRECTIVE",
                    "Unknown directive encountered: " + unknown,
                    unknown,
                    "Check directive name against CSP3 specification or remove"
            ));
        }
    }

    private void checkReportingConfiguration(CspPolicy policy, List<CspIssue> issues) {
        boolean hasReportUri = policy.hasReportUri();
        boolean hasReportTo = policy.hasReportTo();

        if (!hasReportUri && !hasReportTo && policy.getPolicyType() == CspPolicy.PolicyType.REPORT_ONLY) {
            issues.add(new CspIssue(
                    SeverityLevel.LOW,
                    "REPORT_ONLY_WITHOUT_REPORTING",
                    "Report-Only policy has no reporting endpoints configured",
                    "report-uri/report-to",
                    "Add report-uri or report-to directive to collect violation reports"
            ));
        }

        if (hasReportUri && hasReportTo) {
            issues.add(new CspIssue(
                    SeverityLevel.INFO,
                    "DUAL_REPORTING_CONFIG",
                    "Both report-uri and report-to are configured",
                    "report-uri/report-to",
                    "report-uri is deprecated in favor of report-to, consider migrating"
            ));
        }
    }
}
