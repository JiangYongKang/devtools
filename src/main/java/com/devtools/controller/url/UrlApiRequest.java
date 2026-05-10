package com.devtools.controller.url;

public record UrlApiRequest(
        String text,
        String action,
        String charset,
        String style,
        Boolean failFast
) {}
