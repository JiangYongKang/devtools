package com.devtools.treetransform.api;

import java.util.List;

public record TreeTransformApiResponse<T>(
        boolean success,
        String errorCode,
        String errorMessage,
        ErrorDetails errorDetails,
        T data
) {
    public static <T> TreeTransformApiResponse<T> success(T data) {
        return new TreeTransformApiResponse<>(true, null, null, null, data);
    }

    public static <T> TreeTransformApiResponse<T> error(String errorCode, String errorMessage) {
        return new TreeTransformApiResponse<>(false, errorCode, errorMessage, null, null);
    }

    public static <T> TreeTransformApiResponse<T> error(String errorCode, String errorMessage, ErrorDetails errorDetails) {
        return new TreeTransformApiResponse<>(false, errorCode, errorMessage, errorDetails, null);
    }

    public record ErrorDetails(
            List<String> cyclePath,
            List<ConflictView> conflicts,
            String message
    ) {
    }

    public record ConflictView(
            String path,
            String existingValue,
            String newValue,
            String reason
    ) {
    }
}
