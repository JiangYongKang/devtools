package com.devtools.tzschedbound;

import java.util.List;

public record TzSchedBoundBatchResult(
        boolean allSuccess,
        int totalCount,
        int successCount,
        int failureCount,
        boolean truncated,
        List<BatchResultItem> items
) {

    public record BatchResultItem(
            int index,
            boolean success,
            TzSchedBoundResult result,
            String errorCode,
            String errorMessage
    ) {
    }
}
