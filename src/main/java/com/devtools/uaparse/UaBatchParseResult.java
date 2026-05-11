package com.devtools.uaparse;

import java.util.List;

public record UaBatchParseResult(
        boolean allSuccess,
        int totalCount,
        int successCount,
        int failureCount,
        List<BatchResultItem> items
) {

    public record BatchResultItem(
            int index,
            boolean success,
            UaParseResult result,
            String errorCode,
            String errorMessage
    ) {
    }
}
