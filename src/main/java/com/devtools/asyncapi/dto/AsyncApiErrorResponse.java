package com.devtools.asyncapi.dto;

public class AsyncApiErrorResponse {
    private final String errorCode;
    private final String message;
    private final String detail;

    public AsyncApiErrorResponse(String errorCode, String message, String detail) {
        this.errorCode = errorCode;
        this.message = message;
        this.detail = detail;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getMessage() {
        return message;
    }

    public String getDetail() {
        return detail;
    }
}
