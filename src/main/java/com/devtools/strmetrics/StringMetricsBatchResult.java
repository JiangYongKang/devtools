package com.devtools.strmetrics;

import java.util.List;

public record StringMetricsBatchResult(
        boolean success,
        int totalCount,
        int successCount,
        int failureCount,
        List<BatchResultItem> items
) {

    public record BatchResultItem(
            int index,
            boolean success,
            StringMetricsResult result,
            String errorCode,
            String errorMessage
    ) {
    }
}
