package com.devtools.ipv4net;

import java.util.List;

public record Ipv4NetBatchResult(
        boolean allSuccess,
        int totalCount,
        int successCount,
        int failureCount,
        List<BatchResultItem> items
) {
    public record BatchResultItem(
            int index,
            boolean success,
            Ipv4NetResult result,
            String errorCode,
            String errorMessage
    ) {
    }
}
