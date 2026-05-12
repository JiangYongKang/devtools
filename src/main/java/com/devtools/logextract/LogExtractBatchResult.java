package com.devtools.logextract;

import java.util.List;

public record LogExtractBatchResult(
        boolean allSuccess,
        int totalCount,
        int successCount,
        int noMatchCount,
        int failureCount,
        List<BatchResultItem> items
) {

    public record BatchResultItem(
            int index,
            boolean matched,
            LogExtractResult result,
            String errorCode,
            String errorMessage
    ) {
    }
}
