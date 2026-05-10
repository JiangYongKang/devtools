package com.devtools.html;

public record HtmlFormatRequest(
        String htmlString,
        IndentType indentType,
        int indentWidth,
        CommentPolicy commentPolicy,
        ScriptStylePolicy scriptStylePolicy,
        boolean includeStructure,
        int maxInputSizeKb
) {

    public enum IndentType {
        SPACE, TAB
    }

    public enum CommentPolicy {
        KEEP, REMOVE
    }

    public enum ScriptStylePolicy {
        KEEP_AS_IS,
        COMPRESS,
        REMOVE
    }

    public static HtmlFormatRequest withDefaults(String htmlString) {
        return new HtmlFormatRequest(
                htmlString,
                IndentType.SPACE,
                2,
                CommentPolicy.KEEP,
                ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );
    }
}
