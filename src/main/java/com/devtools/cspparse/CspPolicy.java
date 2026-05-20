package com.devtools.cspparse;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CspPolicy {
    private final String originalPolicy;
    private final PolicyType policyType;
    private final List<CspDirective> directives;
    private final Map<CspDirectiveType, CspDirective> directiveMap;
    private final List<String> unknownDirectives;

    public enum PolicyType {
        ENFORCE,
        REPORT_ONLY
    }

    public CspPolicy(String originalPolicy, PolicyType policyType) {
        this.originalPolicy = originalPolicy;
        this.policyType = policyType;
        this.directives = new ArrayList<>();
        this.directiveMap = new HashMap<>();
        this.unknownDirectives = new ArrayList<>();
    }

    public void addDirective(CspDirective directive) {
        if (directive != null) {
            this.directives.add(directive);
            this.directiveMap.put(directive.getType(), directive);
            if (directive.isUnknown()) {
                this.unknownDirectives.add(directive.getOriginalName());
            }
        }
    }

    public boolean hasDirective(CspDirectiveType type) {
        return directiveMap.containsKey(type);
    }

    public CspDirective getDirective(CspDirectiveType type) {
        return directiveMap.get(type);
    }

    public boolean hasDefaultSrc() {
        return hasDirective(CspDirectiveType.DEFAULT_SRC);
    }

    public boolean hasScriptSrc() {
        return hasDirective(CspDirectiveType.SCRIPT_SRC);
    }

    public boolean hasReportUri() {
        return hasDirective(CspDirectiveType.REPORT_URI);
    }

    public boolean hasReportTo() {
        return hasDirective(CspDirectiveType.REPORT_TO);
    }

    public List<String> getReportUris() {
        List<String> uris = new ArrayList<>();
        CspDirective directive = getDirective(CspDirectiveType.REPORT_URI);
        if (directive != null) {
            for (CspSource source : directive.getSources()) {
                uris.add(source.getOriginalValue());
            }
        }
        return uris;
    }

    public List<String> getReportToEndpoints() {
        List<String> endpoints = new ArrayList<>();
        CspDirective directive = getDirective(CspDirectiveType.REPORT_TO);
        if (directive != null) {
            for (CspSource source : directive.getSources()) {
                endpoints.add(source.getOriginalValue());
            }
        }
        return endpoints;
    }

    public String getOriginalPolicy() {
        return originalPolicy;
    }

    public PolicyType getPolicyType() {
        return policyType;
    }

    public List<CspDirective> getDirectives() {
        return new ArrayList<>(directives);
    }

    public int getDirectiveCount() {
        return directives.size();
    }

    public List<String> getUnknownDirectives() {
        return new ArrayList<>(unknownDirectives);
    }

    public boolean hasUnknownDirectives() {
        return !unknownDirectives.isEmpty();
    }
}
