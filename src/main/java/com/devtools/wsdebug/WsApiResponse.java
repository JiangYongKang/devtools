package com.devtools.wsdebug;

public record WsApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage
) {
    public static <T> WsApiResponse<T> success(T data) {
        return new WsApiResponse<>(true, data, null, null);
    }

    public static <T> WsApiResponse<T> error(String errorCode, String errorMessage) {
        return new WsApiResponse<>(false, null, errorCode, errorMessage);
    }
}
