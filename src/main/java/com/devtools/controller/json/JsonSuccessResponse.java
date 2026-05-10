package com.devtools.controller.json;

public record JsonSuccessResponse<T>(
        boolean success,
        T data
) {
    public static <T> JsonSuccessResponse<T> create(T data) {
        return new JsonSuccessResponse<>(true, data);
    }
}
