package com.devtools.service.timestamp;

import java.util.List;

public record BatchResult<T>(
        boolean success,
        int totalCount,
        int successCount,
        int failureCount,
        List<BatchResultItem<T>> items
) {
    public record BatchResultItem<T>(
            int index,
            boolean success,
            T result,
            String errorCode,
            String errorMessage
    ) {}
}
