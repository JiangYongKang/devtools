package com.devtools.textdiff;

public record DiffRequest(
    String leftText,
    String rightText,
    DiffOptions options
) {
}
