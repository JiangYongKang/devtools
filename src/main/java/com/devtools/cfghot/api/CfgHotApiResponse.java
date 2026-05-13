package com.devtools.cfghot.api;

public record CfgHotApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage
) {
    public static <T> CfgHotApiResponse<T> success(T data) {
        return new CfgHotApiResponse<>(true, data, null, null);
    }

    public static <T> CfgHotApiResponse<T> error(String errorCode, String errorMessage) {
        return new CfgHotApiResponse<>(false, null, errorCode, errorMessage);
    }
}
