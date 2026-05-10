package com.devtools.regex;

public record HighlightSpan(
    int matchIndex,
    int start,
    int end
) {
}
