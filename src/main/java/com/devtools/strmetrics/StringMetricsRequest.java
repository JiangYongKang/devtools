package com.devtools.strmetrics;

public record StringMetricsRequest(
        String text,
        LineSeparatorMode lineSeparatorMode,
        CharCountMode charCountMode,
        TrailingNewlineMode trailingNewlineMode,
        String charsetName,
        Integer maxTextLength,
        Integer maxBatchItems
) {

    public LineSeparatorMode lineSeparatorModeOrDefault() {
        return lineSeparatorMode != null ? lineSeparatorMode : LineSeparatorMode.defaultMode();
    }

    public CharCountMode charCountModeOrDefault() {
        return charCountMode != null ? charCountMode : CharCountMode.defaultMode();
    }

    public TrailingNewlineMode trailingNewlineModeOrDefault() {
        return trailingNewlineMode != null ? trailingNewlineMode : TrailingNewlineMode.defaultMode();
    }

    public String charsetNameOrDefault() {
        return charsetName != null && !charsetName.isBlank() ? charsetName : "UTF-8";
    }

    public int maxTextLengthOrDefault() {
        return maxTextLength != null ? maxTextLength : 10_000_000;
    }

    public int maxBatchItemsOrDefault() {
        return maxBatchItems != null ? maxBatchItems : 100;
    }

    public static StringMetricsRequest fromText(String text) {
        return new StringMetricsRequest(text, null, null, null, null, null, null);
    }

    public static StringMetricsRequest fromText(String text, String charsetName) {
        return new StringMetricsRequest(text, null, null, null, charsetName, null, null);
    }
}
