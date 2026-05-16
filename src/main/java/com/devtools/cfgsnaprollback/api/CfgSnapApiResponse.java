package com.devtools.cfgsnaprollback.api;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record CfgSnapApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage
) {
    public static <T> CfgSnapApiResponse<T> success(T data) {
        return new CfgSnapApiResponse<>(true, data, null, null);
    }

    public static <T> CfgSnapApiResponse<T> error(String errorCode, String errorMessage) {
        return new CfgSnapApiResponse<>(false, null, errorCode, errorMessage);
    }
}
