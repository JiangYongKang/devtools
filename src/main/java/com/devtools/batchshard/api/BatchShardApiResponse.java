package com.devtools.batchshard.api;

public record BatchShardApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage,
        Integer maxAllowed
) {
    public static <T> BatchShardApiResponse<T> success(T data) {
        return new BatchShardApiResponse<>(true, data, null, null, null);
    }

    public static <T> BatchShardApiResponse<T> error(String errorCode, String errorMessage) {
        return new BatchShardApiResponse<>(false, null, errorCode, errorMessage, null);
    }

    public static <T> BatchShardApiResponse<T> errorWithLimit(String errorCode, String errorMessage, Integer maxAllowed) {
        return new BatchShardApiResponse<>(false, null, errorCode, errorMessage, maxAllowed);
    }
}
