package com.devtools.tiercache;

public record TierCacheApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage
) {

    public static <T> TierCacheApiResponse<T> success(T data) {
        return new TierCacheApiResponse<>(true, data, null, null);
    }

    public static <T> TierCacheApiResponse<T> error(String errorCode, String errorMessage) {
        return new TierCacheApiResponse<>(false, null, errorCode, errorMessage);
    }
}
