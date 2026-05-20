package com.devtools.ipv6addr;

import java.util.List;

public record Ipv6BatchParseResult(
    boolean allSuccess,
    int totalCount,
    int successCount,
    int failureCount,
    List<BatchItemResult> items
) {
    public record BatchItemResult(
        int index,
        boolean success,
        Ipv6ParseResult result,
        String errorCode,
        String errorMessage,
        String errorComponent
    ) {}
}
