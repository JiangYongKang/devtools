package com.devtools.cspparse;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class CspDirective {
    private final CspDirectiveType type;
    private final String originalName;
    private final List<CspSource> sources;
    private final boolean isUnknown;

    public CspDirective(CspDirectiveType type, String originalName) {
        this.type = type;
        this.originalName = originalName;
        this.sources = new ArrayList<>();
        this.isUnknown = type == CspDirectiveType.UNKNOWN;
    }

    public void addSource(CspSource source) {
        if (source != null) {
            this.sources.add(source);
        }
    }

    public boolean hasUnsafeInline() {
        return sources.stream().anyMatch(CspSource::isUnsafeInline);
    }

    public boolean hasUnsafeEval() {
        return sources.stream().anyMatch(CspSource::isUnsafeEval);
    }

    public boolean hasStrictDynamic() {
        return sources.stream().anyMatch(CspSource::isStrictDynamic);
    }

    public boolean hasNonce() {
        return sources.stream().anyMatch(CspSource::isNonce);
    }

    public boolean hasHash() {
        return sources.stream().anyMatch(CspSource::isHash);
    }

    public boolean hasNone() {
        return sources.stream().anyMatch(s -> "'none'".equals(s.getNormalizedValue()));
    }

    public boolean hasSelf() {
        return sources.stream().anyMatch(s -> "'self'".equals(s.getNormalizedValue()));
    }

    public CspDirectiveType getType() {
        return type;
    }

    public String getOriginalName() {
        return originalName;
    }

    public List<CspSource> getSources() {
        return new ArrayList<>(sources);
    }

    public boolean isUnknown() {
        return isUnknown;
    }

    public String getNormalizedDirective() {
        String sourcesStr = sources.stream()
                .map(CspSource::getNormalizedValue)
                .sorted()
                .collect(Collectors.joining(" "));
        return type.getDirectiveName() + " " + sourcesStr;
    }
}
