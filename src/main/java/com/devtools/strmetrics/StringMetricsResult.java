package com.devtools.strmetrics;

public record StringMetricsResult(
        long codePointCount,
        long graphemeClusterCount,
        long lineCount,
        long byteCount,
        String charsetName,
        boolean hasTrailingNewline,
        LineSeparatorMode lineSeparatorMode,
        CharCountMode charCountMode,
        TrailingNewlineMode trailingNewlineMode
) {
}
