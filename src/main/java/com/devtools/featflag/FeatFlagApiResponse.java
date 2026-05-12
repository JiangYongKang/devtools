package com.devtools.featflag;

public record FeatFlagApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage
) {
    public static <T> FeatFlagApiResponse<T> success(T data) {
        return new FeatFlagApiResponse<>(true, data, null, null);
    }

    public static <T> FeatFlagApiResponse<T> error(String errorCode, String errorMessage) {
        return new FeatFlagApiResponse<>(false, null, errorCode, errorMessage);
    }
}
