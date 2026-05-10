package com.devtools.html;

public record HtmlCompressRequest(
        String htmlString,
        HtmlFormatRequest.CommentPolicy commentPolicy,
        HtmlFormatRequest.ScriptStylePolicy scriptStylePolicy,
        boolean includeStructure,
        int maxInputSizeKb
) {

    public static HtmlCompressRequest withDefaults(String htmlString) {
        return new HtmlCompressRequest(
                htmlString,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );
    }
}
