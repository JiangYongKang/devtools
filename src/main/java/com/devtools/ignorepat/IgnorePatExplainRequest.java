package com.devtools.ignorepat;

import java.util.List;

public record IgnorePatExplainRequest(
        List<String> patterns,
        Integer maxPatternCount,
        Integer maxPatternLength
) {
    public static final int DEFAULT_MAX_PATTERN_COUNT = 200;
    public static final int DEFAULT_MAX_PATTERN_LENGTH = 512;

    public IgnorePatExplainRequest(List<String> patterns) {
        this(patterns, null, null);
    }

    public int maxPatternCountOrDefault() {
        return maxPatternCount == null ? DEFAULT_MAX_PATTERN_COUNT : maxPatternCount;
    }

    public int maxPatternLengthOrDefault() {
        return maxPatternLength == null ? DEFAULT_MAX_PATTERN_LENGTH : maxPatternLength;
    }
}
