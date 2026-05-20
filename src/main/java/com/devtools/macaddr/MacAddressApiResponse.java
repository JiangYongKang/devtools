package com.devtools.macaddr;

public class MacAddressApiResponse<T> {
    private final boolean success;
    private final T data;
    private final String errorCode;
    private final String errorMessage;

    public MacAddressApiResponse(boolean success, T data, String errorCode, String errorMessage) {
        this.success = success;
        this.data = data;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
    }

    public static <T> MacAddressApiResponse<T> ok(T data) {
        return new MacAddressApiResponse<>(true, data, null, null);
    }

    public static <T> MacAddressApiResponse<T> error(String code, String message) {
        return new MacAddressApiResponse<>(false, null, code, message);
    }

    public boolean isSuccess() { return success; }
    public T getData() { return data; }
    public String getErrorCode() { return errorCode; }
    public String getErrorMessage() { return errorMessage; }
}
