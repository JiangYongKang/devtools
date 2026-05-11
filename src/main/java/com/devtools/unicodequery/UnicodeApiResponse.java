package com.devtools.unicodequery;

public record UnicodeApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage,
        String errorDetail
) {

    public static <T> UnicodeApiResponse<T> success(T data) {
        return new UnicodeApiResponse<>(true, data, null, null, null);
    }

    public static <T> UnicodeApiResponse<T> error(String errorCode, String errorMessage) {
        return new UnicodeApiResponse<>(false, null, errorCode, errorMessage, null);
    }

    public static <T> UnicodeApiResponse<T> error(String errorCode, String errorMessage, String errorDetail) {
        return new UnicodeApiResponse<>(false, null, errorCode, errorMessage, errorDetail);
    }
}
