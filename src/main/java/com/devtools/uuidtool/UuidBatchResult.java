package com.devtools.uuidtool;

import java.util.List;

public record UuidBatchResult(
        boolean allSuccess,
        int totalCount,
        int successCount,
        int failureCount,
        List<BatchResultItem> items
) {

    public record BatchResultItem(
            int index,
            boolean success,
            java.util.UUID uuid,
            String canonical,
            String errorCode,
            String errorMessage
    ) {
    }
}
