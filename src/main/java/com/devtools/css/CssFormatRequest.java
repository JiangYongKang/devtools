package com.devtools.css;

public record CssFormatRequest(
        String cssString,
        IndentType indentType,
        int indentWidth,
        CommentPolicy commentPolicy,
        LineWidthPolicy lineWidthPolicy,
        int lineWidth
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

    public enum LineWidthPolicy {
        DISABLED,
        EXPERIMENTAL
    }

    public static CssFormatRequest withDefaults(String cssString) {
        return new CssFormatRequest(
                cssString,
                IndentType.SPACE,
                2,
                CommentPolicy.KEEP_LICENSE_AND_SOURCEMAP,
                LineWidthPolicy.DISABLED,
                80
        );
    }

    public static CssFormatRequest withDefaults(String cssString, IndentType indentType, int indentWidth) {
        return new CssFormatRequest(
                cssString,
                indentType,
                indentWidth,
                CommentPolicy.KEEP_LICENSE_AND_SOURCEMAP,
                LineWidthPolicy.DISABLED,
                80
        );
    }

    public static CssFormatRequest withDefaults(String cssString, CommentPolicy commentPolicy) {
        return new CssFormatRequest(
                cssString,
                IndentType.SPACE,
                2,
                commentPolicy,
                LineWidthPolicy.DISABLED,
                80
        );
    }
}
