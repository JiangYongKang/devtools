package com.devtools.restmock;

import java.util.List;

public record RuleConflictInfo(
        String conflictType,
        String pathPattern,
        String method,
        List<Integer> ruleIndices,
        String description,
        String suggestedFix
) {
}
