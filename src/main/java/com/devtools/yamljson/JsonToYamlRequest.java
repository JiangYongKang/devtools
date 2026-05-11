package com.devtools.yamljson;

public record JsonToYamlRequest(
        String jsonString,
        IndentStyle indentStyle,
        int indentWidth,
        QuoteStyle quoteStyle,
        InlineStyle inlineStyle,
        KeyOrder keyOrder,
        int maxNestingDepth
) {
    public static JsonToYamlRequest withDefaults(String jsonString) {
        return new JsonToYamlRequest(
                jsonString,
                IndentStyle.SPACE,
                2,
                QuoteStyle.AUTO,
                InlineStyle.EXPANDED,
                KeyOrder.RETAIN,
                100
        );
    }
}
