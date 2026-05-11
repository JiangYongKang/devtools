package com.devtools.httpprobe;

import java.util.Map;

public record HttpProbeRequest(
        String url,
        String method,
        Map<String, String> headers,
        String body,
        Integer timeoutMs,
        Integer previewBytes,
        Boolean followRedirects,
        Integer maxRedirects
) {

    public String methodOrDefault() {
        return method != null ? method.toUpperCase() : "GET";
    }

    public int timeoutMsOrDefault() {
        return timeoutMs != null ? timeoutMs : 5000;
    }

    public int previewBytesOrDefault() {
        return previewBytes != null ? previewBytes : 4096;
    }

    public boolean followRedirectsOrDefault() {
        return Boolean.TRUE.equals(followRedirects);
    }

    public int maxRedirectsOrDefault() {
        return maxRedirects != null ? maxRedirects : 3;
    }
}
