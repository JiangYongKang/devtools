package com.devtools.nestedpath;

import java.util.List;

public class NestedPathApiResponses {

    public record SuccessResponse(
            boolean success,
            Object data,
            String pathVersion
    ) {
        public static SuccessResponse create(Object data) {
            return new SuccessResponse(true, data, PathParser.VERSION);
        }
    }

    public record ErrorResponse(
            boolean success,
            String errorCode,
            String errorMessage,
            String path,
            Integer position,
            Object expected,
            Object actual
    ) {
        public static ErrorResponse create(NestedPathException e) {
            return new ErrorResponse(
                    false,
                    e.getErrorCode(),
                    e.getMessage(),
                    e.getPath(),
                    e.getPosition() >= 0 ? e.getPosition() : null,
                    e.getExpected(),
                    e.getActual()
            );
        }

        public static ErrorResponse create(String errorCode, String message) {
            return new ErrorResponse(false, errorCode, message, null, null, null, null);
        }
    }

    public record BatchResultItem(
            int index,
            String path,
            boolean success,
            Object result,
            String errorCode,
            String errorMessage
    ) {
        public static BatchResultItem fromServiceResult(NestedPathService.BatchOperationResult r) {
            return new BatchResultItem(
                    r.index(),
                    r.path(),
                    r.success(),
                    r.result(),
                    r.errorCode(),
                    r.errorMessage()
            );
        }
    }

    public record BatchResponse(
            boolean success,
            List<BatchResultItem> results,
            int totalCount,
            int successCount,
            int failureCount,
            String pathVersion
    ) {
        public static BatchResponse create(List<BatchResultItem> items) {
            int success = 0;
            int failure = 0;
            for (BatchResultItem item : items) {
                if (item.success()) {
                    success++;
                } else {
                    failure++;
                }
            }
            return new BatchResponse(failure == 0, items, items.size(), success, failure, PathParser.VERSION);
        }
    }
}
