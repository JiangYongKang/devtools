package com.devtools.optlock;

import java.util.List;

public record OptLockApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage
) {
    public static <T> OptLockApiResponse<T> success(T data) {
        return new OptLockApiResponse<>(true, data, null, null);
    }

    public static <T> OptLockApiResponse<T> error(String errorCode, String errorMessage) {
        return new OptLockApiResponse<>(false, null, errorCode, errorMessage);
    }

    public record BatchResultData(
            boolean allSuccess,
            int totalCount,
            int successCount,
            int conflictCount,
            int errorCount,
            List<ResultItem> items
    ) {
        public record ResultItem(
                boolean success,
                String entityKey,
                Object currentVersion,
                Object expectVersion,
                Object committedVersion,
                String errorCode,
                String errorMessage
        ) {
            public static ResultItem from(OptLockResult result) {
                return new ResultItem(
                        result.success(),
                        result.entityKey(),
                        result.currentVersion(),
                        result.expectVersion(),
                        result.committedVersion(),
                        result.errorCode(),
                        result.errorMessage()
                );
            }
        }

        public static BatchResultData from(OptLockBatchResult result) {
            List<ResultItem> items = result.items().stream()
                    .map(ResultItem::from)
                    .toList();
            return new BatchResultData(
                    result.allSuccess(),
                    result.totalCount(),
                    result.successCount(),
                    result.conflictCount(),
                    result.errorCount(),
                    items
            );
        }
    }
}
