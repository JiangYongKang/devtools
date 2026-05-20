package com.devtools.dnsrr;

public class DnsApiResponse<T> {
    private final boolean success;
    private final T data;
    private final String errorCode;
    private final String errorMessage;

    public DnsApiResponse(boolean success, T data, String errorCode, String errorMessage) {
        this.success = success;
        this.data = data;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
    }

    public static <T> DnsApiResponse<T> ok(T data) {
        return new DnsApiResponse<>(true, data, null, null);
    }

    public static <T> DnsApiResponse<T> error(String errorCode, String errorMessage) {
        return new DnsApiResponse<>(false, null, errorCode, errorMessage);
    }

    public boolean isSuccess() { return success; }
    public T getData() { return data; }
    public String getErrorCode() { return errorCode; }
    public String getErrorMessage() { return errorMessage; }
}
