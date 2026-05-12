package com.devtools.distlock.api;

public record DistLockApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage
) {

    public static <T> DistLockApiResponse<T> success(T data) {
        return new DistLockApiResponse<>(true, data, null, null);
    }

    public static <T> DistLockApiResponse<T> error(String errorCode, String errorMessage) {
        return new DistLockApiResponse<>(false, null, errorCode, errorMessage);
    }
}
