package com.devtools.service.json;

public record JsonFormatRequest(
        String jsonString,
        IndentType indentType,
        int indentWidth,
        boolean sortKeys
) {

    public enum IndentType {
        SPACE, TAB
    }

    public static JsonFormatRequest withDefaults(String jsonString) {
        return new JsonFormatRequest(jsonString, IndentType.SPACE, 2, false);
    }
}
