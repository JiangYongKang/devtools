package com.devtools.restmock;

import java.util.List;

public record RestMockValidateRequest(
        List<MockRule> rules,
        Integer maxRuleCount,
        Integer maxRuleBytes,
        Boolean enablePathConflictDetection
) {
    public static final int DEFAULT_MAX_RULE_COUNT = 100;
    public static final int DEFAULT_MAX_RULE_BYTES = 64 * 1024;

    public Integer maxRuleCountOrDefault() {
        return maxRuleCount != null ? maxRuleCount : DEFAULT_MAX_RULE_COUNT;
    }

    public Integer maxRuleBytesOrDefault() {
        return maxRuleBytes != null ? maxRuleBytes : DEFAULT_MAX_RULE_BYTES;
    }

    public Boolean enablePathConflictDetectionOrDefault() {
        return enablePathConflictDetection != null ? enablePathConflictDetection : true;
    }
}
