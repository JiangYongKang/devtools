package com.devtools.envkv;

public record EnvKvParseRequest(
        String content,
        Boolean stripExportPrefix,
        String commentPrefix,
        Integer maxLineLength,
        Integer maxLineCount,
        Integer maxInputSizeKb
) {
    public EnvKvParseRequest(String content) {
        this(content, null, null, null, null, null);
    }

    public boolean stripExportPrefixOrDefault() {
        return stripExportPrefix == null ? false : stripExportPrefix;
    }

    public String commentPrefixOrDefault() {
        return commentPrefix == null ? "#" : commentPrefix;
    }

    public int maxLineLengthOrDefault() {
        return maxLineLength == null ? 4096 : maxLineLength;
    }

    public int maxLineCountOrDefault() {
        return maxLineCount == null ? 10000 : maxLineCount;
    }

    public int maxInputSizeKbOrDefault() {
        return maxInputSizeKb == null ? 512 : maxInputSizeKb;
    }
}
