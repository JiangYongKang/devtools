package com.devtools.grayrouter.api;

public record GrayRouterApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage
) {
    public static <T> GrayRouterApiResponse<T> success(T data) {
        return new GrayRouterApiResponse<>(true, data, null, null);
    }

    public static <T> GrayRouterApiResponse<T> error(String errorCode, String errorMessage) {
        return new GrayRouterApiResponse<>(false, null, errorCode, errorMessage);
    }
}
