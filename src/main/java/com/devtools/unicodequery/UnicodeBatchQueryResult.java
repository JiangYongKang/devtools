package com.devtools.unicodequery;

import java.util.List;

public record UnicodeBatchQueryResult(
        boolean allSuccess,
        int totalCount,
        int successCount,
        int failureCount,
        List<BatchResultItem> items
) {

    public record BatchResultItem(
            int index,
            boolean success,
            Object result,
            String errorCode,
            String errorMessage
    ) {
    }
}
