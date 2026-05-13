package com.devtools.maskjson;

public record MaskRule(
        String pathPattern,
        MaskRuleType ruleType,
        Integer keepPrefix,
        Integer keepSuffix,
        String hashSalt,
        String maskChar,
        String description,
        Boolean reversible
) {
    public MaskRule(String pathPattern, MaskRuleType ruleType) {
        this(pathPattern, ruleType, null, null, null, null, null, null);
    }

    public MaskRule {
        if (pathPattern == null || pathPattern.isBlank()) {
            throw new IllegalArgumentException("pathPattern cannot be blank");
        }
        if (ruleType == null) {
            throw new IllegalArgumentException("ruleType cannot be null");
        }
    }
}
