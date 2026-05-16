package com.devtools.apiversioning;

public record ApiErrorResponse(
        boolean success,
        String errorCode,
        String message,
        String detail
) {
    public static ApiErrorResponse of(ApiVersioningException ex) {
        return new ApiErrorResponse(false, ex.getErrorCode().getCode(), ex.getMessage(), ex.getDetail());
    }
}
