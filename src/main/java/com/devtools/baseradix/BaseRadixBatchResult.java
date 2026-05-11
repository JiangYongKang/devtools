package com.devtools.baseradix;

import java.util.List;

public record BaseRadixBatchResult(
        boolean allSuccess,
        int totalCount,
        int successCount,
        int failureCount,
        List<BatchResultItem> items
) {

    public record BatchResultItem(
            int index,
            boolean success,
            BaseRadixConvertResult result,
            String errorCode,
            String errorMessage
    ) {
    }
}
