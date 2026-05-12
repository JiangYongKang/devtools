package com.devtools.restmock;

import java.util.List;

public record RestMockValidateResult(
        int totalRules,
        int validRules,
        int invalidRules,
        int conflictGroups,
        List<RuleSummary> summaries,
        List<RuleConflictInfo> conflicts,
        List<ValidationError> errors,
        String normalizedHash
) {
}
