package com.devtools.mimehint;

public record MimeHintApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage,
        String errorDetail
) {

    public static <T> MimeHintApiResponse<T> success(T data) {
        return new MimeHintApiResponse<>(true, data, null, null, null);
    }

    public static <T> MimeHintApiResponse<T> error(String errorCode, String errorMessage) {
        return new MimeHintApiResponse<>(false, null, errorCode, errorMessage, null);
    }

    public static <T> MimeHintApiResponse<T> error(String errorCode, String errorMessage, String errorDetail) {
        return new MimeHintApiResponse<>(false, null, errorCode, errorMessage, errorDetail);
    }
}
