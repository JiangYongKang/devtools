package com.devtools.reqtrace;

import java.util.Map;

public record ReqTraceResult(
        String traceId,
        String spanId,
        String parentSpanId,
        Integer nestingDepth,
        Map<String, String> responseHeaders,
        String shortTraceId
) {}
