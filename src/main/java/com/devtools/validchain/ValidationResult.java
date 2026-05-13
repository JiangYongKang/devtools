package com.devtools.validchain;

import java.util.List;

public record ValidationResult(
        boolean valid,
        int totalRulesEvaluated,
        int shortCircuited,
        List<Violation> violations
) {
    public static ValidationResult success(int totalRulesEvaluated) {
        return new ValidationResult(true, totalRulesEvaluated, 0, List.of());
    }

    public static ValidationResult failed(int totalRulesEvaluated, int shortCircuited, List<Violation> violations) {
        return new ValidationResult(false, totalRulesEvaluated, shortCircuited, violations);
    }
}
