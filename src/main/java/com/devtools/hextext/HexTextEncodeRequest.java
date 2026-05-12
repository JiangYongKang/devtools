package com.devtools.hextext;

public record HexTextEncodeRequest(
        String text,
        String separator,
        String caseStyle,
        Integer maxInputKb
) {

    public HexTextEncodeRequest {
        if (maxInputKb == null) {
            maxInputKb = 1024;
        }
    }

    public static HexTextEncodeRequest withDefaults(String text) {
        return new HexTextEncodeRequest(text, null, null, 1024);
    }

    public SeparatorStyle separatorOrDefault() {
        if (separator == null) {
            return SeparatorStyle.NONE;
        }
        try {
            return SeparatorStyle.valueOf(separator.toUpperCase());
        } catch (IllegalArgumentException e) {
            return SeparatorStyle.NONE;
        }
    }

    public CaseStyle caseStyleOrDefault() {
        if (caseStyle == null) {
            return CaseStyle.LOWER;
        }
        try {
            return CaseStyle.valueOf(caseStyle.toUpperCase());
        } catch (IllegalArgumentException e) {
            return CaseStyle.LOWER;
        }
    }

    public int maxInputKbOrDefault() {
        return maxInputKb != null ? maxInputKb : 1024;
    }

    public enum SeparatorStyle {
        NONE,
        SPACE,
        COMMA,
        COLON,
        HYPHEN,
        NEWLINE
    }

    public enum CaseStyle {
        LOWER,
        UPPER
    }
}
