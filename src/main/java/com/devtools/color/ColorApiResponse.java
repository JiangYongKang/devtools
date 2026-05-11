package com.devtools.color;

public record ColorApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage
) {

    public static <T> ColorApiResponse<T> success(T data) {
        return new ColorApiResponse<>(true, data, null, null);
    }

    public static <T> ColorApiResponse<T> error(String errorCode, String errorMessage) {
        return new ColorApiResponse<>(false, null, errorCode, errorMessage);
    }
}
