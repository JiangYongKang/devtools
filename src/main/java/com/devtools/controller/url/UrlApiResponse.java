package com.devtools.controller.url;

public record UrlApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage
) {
    public static <T> UrlApiResponse<T> success(T data) {
        return new UrlApiResponse<>(true, data, null, null);
    }

    public static <T> UrlApiResponse<T> error(String errorCode, String errorMessage) {
        return new UrlApiResponse<>(false, null, errorCode, errorMessage);
    }
}
