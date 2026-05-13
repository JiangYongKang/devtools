package com.devtools.validchain;

import java.util.List;

public record ValidateApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage
) {
    public static <T> ValidateApiResponse<T> success(T data) {
        return new ValidateApiResponse<>(true, data, null, null);
    }

    public static <T> ValidateApiResponse<T> error(String errorCode, String errorMessage) {
        return new ValidateApiResponse<>(false, null, errorCode, errorMessage);
    }
}
