package com.devtools.jsfmt;

public record JsFormatRequest(
        String jsString,
        IndentType indentType,
        int indentWidth,
        CommentPolicy commentPolicy,
        QuoteStyle quoteStyle,
        boolean quoteProperties,
        int maxInputSizeKb
) {

    public enum IndentType {
        SPACE, TAB
    }

    public enum CommentPolicy {
        REMOVE_ALL,
        KEEP_LICENSE,
        KEEP_SOURCEMAP,
        KEEP_LICENSE_AND_SOURCEMAP,
        KEEP_ALL
    }

    public enum QuoteStyle {
        PRESERVE,
        SINGLE,
        DOUBLE
    }

    public static JsFormatRequest withDefaults(String jsString) {
        return new JsFormatRequest(
                jsString,
                IndentType.SPACE,
                2,
                CommentPolicy.KEEP_LICENSE_AND_SOURCEMAP,
                QuoteStyle.PRESERVE,
                false,
                1024
        );
    }

    public static JsFormatRequest withDefaults(String jsString, IndentType indentType, int indentWidth) {
        return new JsFormatRequest(
                jsString,
                indentType,
                indentWidth,
                CommentPolicy.KEEP_LICENSE_AND_SOURCEMAP,
                QuoteStyle.PRESERVE,
                false,
                1024
        );
    }

    public IndentType indentTypeOrDefault() {
        return indentType != null ? indentType : IndentType.SPACE;
    }

    public int indentWidthOrDefault() {
        return indentWidth > 0 ? indentWidth : 2;
    }

    public CommentPolicy commentPolicyOrDefault() {
        return commentPolicy != null ? commentPolicy : CommentPolicy.KEEP_LICENSE_AND_SOURCEMAP;
    }

    public QuoteStyle quoteStyleOrDefault() {
        return quoteStyle != null ? quoteStyle : QuoteStyle.PRESERVE;
    }

    public int maxInputSizeKbOrDefault() {
        return maxInputSizeKb > 0 ? maxInputSizeKb : 1024;
    }
}
