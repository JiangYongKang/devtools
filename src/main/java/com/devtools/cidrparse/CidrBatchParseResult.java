package com.devtools.cidrparse;

import java.util.List;

public record CidrBatchParseResult(
        boolean allSuccess,
        int totalCount,
        int successCount,
        int failureCount,
        List<BatchResultItem> items
) {
    public record BatchResultItem(
            int index,
            boolean success,
            CidrParseResult result,
            String errorCode,
            String errorMessage,
            String errorComponent
    ) {
    }
}
