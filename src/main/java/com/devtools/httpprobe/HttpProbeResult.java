package com.devtools.httpprobe;

import java.util.List;
import java.util.Map;

public record HttpProbeResult(
        String targetUrl,
        String effectiveUrl,
        String method,
        int statusCode,
        String statusMessage,
        String protocol,
        Map<String, List<String>> headers,
        boolean bodyTruncated,
        long bodySizeBytes,
        String bodyPreview,
        long requestTimeMs,
        int redirectCount,
        String errorCategory
) {
}
