package com.devtools.restmock;

import java.util.List;
import java.util.Map;

public record RuleSummary(
        String path,
        String method,
        Integer statusCode,
        String contentType,
        Integer priority,
        Integer bodyLength,
        boolean hasTemplatePlaceholders,
        List<String> placeholders,
        String pathType,
        Map<String, String> headerSummary
) {
}
