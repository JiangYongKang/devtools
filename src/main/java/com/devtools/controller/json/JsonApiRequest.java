package com.devtools.controller.json;

public record JsonApiRequest(
        String jsonString,
        String indentType,
        Integer indentWidth,
        Boolean sortKeys,
        String query,
        String searchTarget,
        String matchMode,
        Boolean caseSensitive
) {
}
