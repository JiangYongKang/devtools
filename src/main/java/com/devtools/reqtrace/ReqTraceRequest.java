package com.devtools.reqtrace;

import java.util.Map;

public record ReqTraceRequest(
        Map<String, String> headers
) {}
