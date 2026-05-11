package com.devtools.color;

import java.util.List;

public record ColorBatchResult(
        boolean allSuccess,
        int totalCount,
        int successCount,
        int failureCount,
        List<BatchResultItem> items
) {

    public static record BatchResultItem(
            int index,
            boolean success,
            ColorConvertResult result,
            String errorCode,
            String errorMessage
    ) {}
}
