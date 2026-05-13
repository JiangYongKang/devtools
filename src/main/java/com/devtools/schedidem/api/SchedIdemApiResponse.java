package com.devtools.schedidem.api;

public record SchedIdemApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage
) {

    public static <T> SchedIdemApiResponse<T> success(T data) {
        return new SchedIdemApiResponse<>(true, data, null, null);
    }

    public static <T> SchedIdemApiResponse<T> error(String errorCode, String errorMessage) {
        return new SchedIdemApiResponse<>(false, null, errorCode, errorMessage);
    }
}
