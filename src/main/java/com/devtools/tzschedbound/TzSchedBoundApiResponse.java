package com.devtools.tzschedbound;

public record TzSchedBoundApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage
) {

    public static <T> TzSchedBoundApiResponse<T> success(T data) {
        return new TzSchedBoundApiResponse<>(true, data, null, null);
    }

    public static <T> TzSchedBoundApiResponse<T> error(String errorCode, String errorMessage) {
        return new TzSchedBoundApiResponse<>(false, null, errorCode, errorMessage);
    }
}
