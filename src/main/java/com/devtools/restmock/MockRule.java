package com.devtools.restmock;

import java.util.Map;

public record MockRule(
        String path,
        String method,
        Integer statusCode,
        Map<String, String> headers,
        String body,
        String contentType,
        String bodyTemplateType,
        Integer priority
) {
    public static final int DEFAULT_PRIORITY = 0;

    public Integer priorityOrDefault() {
        return priority != null ? priority : DEFAULT_PRIORITY;
    }

    public String contentTypeOrDefault() {
        return contentType != null ? contentType : "application/json";
    }

    public String bodyTemplateTypeOrDefault() {
        return bodyTemplateType != null ? bodyTemplateType : "json";
    }
}
