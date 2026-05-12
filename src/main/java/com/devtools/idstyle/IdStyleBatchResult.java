package com.devtools.idstyle;

import java.util.List;

public record IdStyleBatchResult(
        boolean allSuccess,
        int totalCount,
        int successCount,
        int failureCount,
        List<BatchResultItem> items
) {
    public record BatchResultItem(
            int index,
            boolean success,
            IdStyleConvertResult result,
            String errorCode,
            String errorMessage
    ) {
    }
}
