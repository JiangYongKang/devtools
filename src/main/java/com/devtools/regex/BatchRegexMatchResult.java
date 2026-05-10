package com.devtools.regex;

import java.util.List;

public record BatchRegexMatchResult(
    boolean allSuccess,
    int totalItems,
    int successCount,
    int failureCount,
    List<BatchResultItem> items
) {

    public record BatchResultItem(
        int index,
        boolean success,
        RegexMatchResult result,
        String errorCode,
        String errorMessage
    ) {
    }
}
