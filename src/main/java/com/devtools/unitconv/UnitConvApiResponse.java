package com.devtools.unitconv;

public record UnitConvApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage
) {

    public static <T> UnitConvApiResponse<T> success(T data) {
        return new UnitConvApiResponse<>(true, data, null, null);
    }

    public static <T> UnitConvApiResponse<T> error(String errorCode, String errorMessage) {
        return new UnitConvApiResponse<>(false, null, errorCode, errorMessage);
    }
}
