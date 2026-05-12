package com.devtools.sensword;

public record SensWordApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage
) {

    public static <T> SensWordApiResponse<T> success(T data) {
        return new SensWordApiResponse<>(true, data, null, null);
    }

    public static <T> SensWordApiResponse<T> error(String errorCode, String errorMessage) {
        return new SensWordApiResponse<>(false, null, errorCode, errorMessage);
    }
}
