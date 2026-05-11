package com.devtools.httpprobe;

import java.io.Closeable;
import java.util.List;
import java.util.Map;

public interface HttpClientAdapter extends Closeable {

    interface Response {
        int statusCode();
        String statusMessage();
        String protocol();
        Map<String, List<String>> headers();
        java.io.InputStream bodyStream();
        String effectiveUrl();
        int redirectCount();
    }

    Response execute(
            String url,
            String method,
            Map<String, String> headers,
            String body,
            int timeoutMs,
            boolean followRedirects,
            int maxRedirects
    ) throws HttpProbeException;
}
