package com.devtools.yamljson;

public record YamlToJsonRequest(
        String yamlString,
        IndentStyle indentStyle,
        int indentWidth,
        KeyOrder keyOrder,
        int maxNestingDepth
) {
    public static YamlToJsonRequest withDefaults(String yamlString) {
        return new YamlToJsonRequest(
                yamlString,
                IndentStyle.SPACE,
                2,
                KeyOrder.RETAIN,
                100
        );
    }
}
