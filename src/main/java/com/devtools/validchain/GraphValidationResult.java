package com.devtools.validchain;

import java.util.List;

public record GraphValidationResult(
        boolean valid,
        List<String> cycleRules,
        List<String> unreachableRules,
        String errorMessage
) {
    public static GraphValidationResult success() {
        return new GraphValidationResult(true, List.of(), List.of(), null);
    }

    public static GraphValidationResult cycle(List<String> cycleRules) {
        return new GraphValidationResult(false, cycleRules, List.of(),
                "Rule graph contains cycle: " + cycleRules);
    }

    public static GraphValidationResult unreachable(List<String> unreachableRules) {
        return new GraphValidationResult(false, List.of(), unreachableRules,
                "Unreachable rules detected: " + unreachableRules);
    }
}
