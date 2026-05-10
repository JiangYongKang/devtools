package com.devtools.service.url;

public record UrlEncodeDecodeRequest(
        String text,
        String action,
        String charset,
        UrlEncodeStyle style
) {}
