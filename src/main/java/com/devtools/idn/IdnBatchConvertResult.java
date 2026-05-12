package com.devtools.idn;

import java.util.List;

public record IdnBatchConvertResult(
        boolean allSuccess,
        int totalCount,
        int successCount,
        int failureCount,
        List<BatchResultItem> items
) {

    public record BatchResultItem(
            int index,
            boolean success,
            IdnConvertResult result,
            String errorCode,
            String errorMessage,
            String errorComponent
    ) {
    }
}
