package com.devtools.ignorepat;

import java.util.List;

public record IgnorePatExplainResult(
        int totalPatterns,
        int supportedCount,
        int unsupportedCount,
        List<PatternExplanation> explanations
) {
}
