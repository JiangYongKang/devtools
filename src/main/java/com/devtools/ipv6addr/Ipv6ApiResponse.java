package com.devtools.ipv6addr;

public record Ipv6ApiResponse<T>(
    boolean success,
    T data,
    String errorCode,
    String errorMessage,
    String errorComponent
) {
    public static <T> Ipv6ApiResponse<T> success(T data) {
        return new Ipv6ApiResponse<>(true, data, null, null, null);
    }

    public static <T> Ipv6ApiResponse<T> error(String errorCode, String errorMessage, String errorComponent) {
        return new Ipv6ApiResponse<>(false, null, errorCode, errorMessage, errorComponent);
    }
}
