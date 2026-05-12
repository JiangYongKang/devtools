package com.devtools.pemview;

public record PemViewApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage
) {
    public static <T> PemViewApiResponse<T> success(T data) {
        return new PemViewApiResponse<>(true, data, null, null);
    }

    public static <T> PemViewApiResponse<T> error(String errorCode, String errorMessage) {
        return new PemViewApiResponse<>(false, null, errorCode, errorMessage);
    }
}
