package com.devtools.service.url;

public enum UrlEncodeStyle {
    URI_COMPONENT,
    FORM;

    public static UrlEncodeStyle fromName(String name) {
        if (name == null || name.isBlank()) {
            return URI_COMPONENT;
        }
        try {
            return valueOf(name.toUpperCase());
        } catch (IllegalArgumentException e) {
            return URI_COMPONENT;
        }
    }
}
