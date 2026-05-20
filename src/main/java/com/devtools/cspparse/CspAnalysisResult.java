package com.devtools.cspparse;

import java.util.ArrayList;
import java.util.List;

public class CspAnalysisResult {
    private final String policyVersion;
    private final double confidence;
    private final CspPolicy policy;
    private final List<CspIssue> issues;
    private final List<String> normalizedDirectives;
    private final List<String> reportUris;
    private final List<String> reportToEndpoints;
    private final boolean hasUnsafeInline;
    private final boolean hasUnsafeEval;
    private final boolean hasStrictDynamic;
    private final boolean hasNonce;
    private final boolean hasHash;
    private final boolean hasDefaultSrc;
    private final boolean hasUnknownDirectives;

    public static class Builder {
        private String policyVersion;
        private double confidence;
        private CspPolicy policy;
        private List<CspIssue> issues = new ArrayList<>();
        private List<String> normalizedDirectives = new ArrayList<>();
        private List<String> reportUris = new ArrayList<>();
        private List<String> reportToEndpoints = new ArrayList<>();
        private boolean hasUnsafeInline;
        private boolean hasUnsafeEval;
        private boolean hasStrictDynamic;
        private boolean hasNonce;
        private boolean hasHash;
        private boolean hasDefaultSrc;
        private boolean hasUnknownDirectives;

        public Builder policyVersion(String policyVersion) {
            this.policyVersion = policyVersion;
            return this;
        }

        public Builder confidence(double confidence) {
            this.confidence = confidence;
            return this;
        }

        public Builder policy(CspPolicy policy) {
            this.policy = policy;
            return this;
        }

        public Builder addIssue(CspIssue issue) {
            if (issue != null) {
                this.issues.add(issue);
            }
            return this;
        }

        public Builder addAllIssues(List<CspIssue> issues) {
            if (issues != null) {
                this.issues.addAll(issues);
            }
            return this;
        }

        public Builder addNormalizedDirective(String directive) {
            if (directive != null) {
                this.normalizedDirectives.add(directive);
            }
            return this;
        }

        public Builder addAllReportUris(List<String> uris) {
            if (uris != null) {
                this.reportUris.addAll(uris);
            }
            return this;
        }

        public Builder addAllReportToEndpoints(List<String> endpoints) {
            if (endpoints != null) {
                this.reportToEndpoints.addAll(endpoints);
            }
            return this;
        }

        public Builder hasUnsafeInline(boolean value) {
            this.hasUnsafeInline = value;
            return this;
        }

        public Builder hasUnsafeEval(boolean value) {
            this.hasUnsafeEval = value;
            return this;
        }

        public Builder hasStrictDynamic(boolean value) {
            this.hasStrictDynamic = value;
            return this;
        }

        public Builder hasNonce(boolean value) {
            this.hasNonce = value;
            return this;
        }

        public Builder hasHash(boolean value) {
            this.hasHash = value;
            return this;
        }

        public Builder hasDefaultSrc(boolean value) {
            this.hasDefaultSrc = value;
            return this;
        }

        public Builder hasUnknownDirectives(boolean value) {
            this.hasUnknownDirectives = value;
            return this;
        }

        public CspAnalysisResult build() {
            return new CspAnalysisResult(this);
        }
    }

    private CspAnalysisResult(Builder builder) {
        this.policyVersion = builder.policyVersion;
        this.confidence = builder.confidence;
        this.policy = builder.policy;
        this.issues = List.copyOf(builder.issues);
        this.normalizedDirectives = List.copyOf(builder.normalizedDirectives);
        this.reportUris = List.copyOf(builder.reportUris);
        this.reportToEndpoints = List.copyOf(builder.reportToEndpoints);
        this.hasUnsafeInline = builder.hasUnsafeInline;
        this.hasUnsafeEval = builder.hasUnsafeEval;
        this.hasStrictDynamic = builder.hasStrictDynamic;
        this.hasNonce = builder.hasNonce;
        this.hasHash = builder.hasHash;
        this.hasDefaultSrc = builder.hasDefaultSrc;
        this.hasUnknownDirectives = builder.hasUnknownDirectives;
    }

    public String getPolicyVersion() {
        return policyVersion;
    }

    public double getConfidence() {
        return confidence;
    }

    public CspPolicy getPolicy() {
        return policy;
    }

    public List<CspIssue> getIssues() {
        return issues;
    }

    public List<String> getNormalizedDirectives() {
        return normalizedDirectives;
    }

    public List<String> getReportUris() {
        return reportUris;
    }

    public List<String> getReportToEndpoints() {
        return reportToEndpoints;
    }

    public boolean isHasUnsafeInline() {
        return hasUnsafeInline;
    }

    public boolean isHasUnsafeEval() {
        return hasUnsafeEval;
    }

    public boolean isHasStrictDynamic() {
        return hasStrictDynamic;
    }

    public boolean isHasNonce() {
        return hasNonce;
    }

    public boolean isHasHash() {
        return hasHash;
    }

    public boolean isHasDefaultSrc() {
        return hasDefaultSrc;
    }

    public boolean isHasUnknownDirectives() {
        return hasUnknownDirectives;
    }

    public boolean hasBlockingIssues() {
        return issues.stream().anyMatch(i -> i.getSeverity() == SeverityLevel.CRITICAL || i.getSeverity() == SeverityLevel.HIGH);
    }
}
