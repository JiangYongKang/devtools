package com.devtools.textdiff;

public record TextDiffApiRequest(
    String leftText,
    String rightText,
    String granularity,
    Boolean ignoreWhitespace,
    Boolean normalizeNewlines
) {
}
