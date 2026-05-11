package com.devtools.jwtpayload;

public record JwtApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage
) {
    public static <T> JwtApiResponse<T> success(T data) {
        return new JwtApiResponse<>(true, data, null, null);
    }

    public static <T> JwtApiResponse<T> error(String errorCode, String errorMessage) {
        return new JwtApiResponse<>(false, null, errorCode, errorMessage);
    }
}
