package com.devtools.yamljson;

public record ConvertApiRequest(
        String input,
        String indentStyle,
        Integer indentWidth,
        String quoteStyle,
        String inlineStyle,
        String keyOrder,
        Integer maxNestingDepth
) {
}
