package com.devtools.depcmatrix;

public class DepcMatrixApiResponse<T> {

    private final boolean success;
    private final T data;
    private final String errorCode;
    private final String errorMessage;
    private final String errorDetail;

    private DepcMatrixApiResponse(boolean success, T data,
                                   String errorCode, String errorMessage, String errorDetail) {
        this.success = success;
        this.data = data;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.errorDetail = errorDetail;
    }

    public static <T> DepcMatrixApiResponse<T> success(T data) {
        return new DepcMatrixApiResponse<>(true, data, null, null, null);
    }

    public static <T> DepcMatrixApiResponse<T> error(String errorCode, String errorMessage) {
        return new DepcMatrixApiResponse<>(false, null, errorCode, errorMessage, null);
    }

    public static <T> DepcMatrixApiResponse<T> error(String errorCode, String errorMessage, String errorDetail) {
        return new DepcMatrixApiResponse<>(false, null, errorCode, errorMessage, errorDetail);
    }

    public boolean isSuccess() {
        return success;
    }

    public T getData() {
        return data;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public String getErrorDetail() {
        return errorDetail;
    }
}
