package com.devtools.ignorepat;

public record PatternExplanation(
        String pattern,
        int index,
        boolean supported,
        boolean isNegation,
        boolean isDirectoryOnly,
        String effect,
        String detail,
        String unsupportedReason
) {
}
