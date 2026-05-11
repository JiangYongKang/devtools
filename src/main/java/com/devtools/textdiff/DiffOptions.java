package com.devtools.textdiff;

public record DiffOptions(
    DiffGranularity granularity,
    boolean ignoreWhitespace,
    boolean normalizeNewlines
) {
    public static DiffOptions defaultOptions() {
        return new DiffOptions(DiffGranularity.LINE, false, true);
    }
}
