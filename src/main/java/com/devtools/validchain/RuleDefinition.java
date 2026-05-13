package com.devtools.validchain;

import java.util.Collections;
import java.util.List;
import java.util.Map;

public record RuleDefinition(
        String ruleId,
        RuleType ruleType,
        String targetField,
        List<String> dependentFields,
        String errorCode,
        String messageKey,
        Map<String, String> messageParams,
        int priority,
        boolean failFast
) {
    public RuleDefinition {
        if (ruleId == null || ruleId.isBlank()) {
            throw new ValidChainException("INVALID_RULE", "ruleId cannot be blank");
        }
        if (errorCode == null || errorCode.isBlank()) {
            throw new ValidChainException("INVALID_RULE", "errorCode cannot be blank");
        }
        if (dependentFields == null) {
            dependentFields = Collections.emptyList();
        }
        if (messageParams == null) {
            messageParams = Collections.emptyMap();
        }
    }
}
