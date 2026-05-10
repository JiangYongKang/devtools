package com.devtools.service.json;

public record JsonCompressRequest(
        String jsonString,
        boolean sortKeys
) {

    public static JsonCompressRequest withDefaults(String jsonString) {
        return new JsonCompressRequest(jsonString, false);
    }
}
