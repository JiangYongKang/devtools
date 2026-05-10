package com.devtools.service.url;

public record UrlEncodeDecodeResult(
        String result,
        String charset,
        String action,
        UrlEncodeStyle style
) {}
