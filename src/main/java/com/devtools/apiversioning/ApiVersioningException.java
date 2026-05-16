package com.devtools.apiversioning;

public class ApiVersioningException extends RuntimeException {

    public enum ErrorCode {
        INVALID_VERSION_FORMAT("invalid-version-format"),
        VERSION_NOT_SUPPORTED("version-not-supported"),
        VERSION_REJECTED("version-rejected"),
        HEADER_TOO_LARGE("header-too-large"),
        MUTUALLY_EXCLUSIVE_PARAMS("mutually-exclusive-params"),
        INVALID_PREVIEW_CHANNEL("invalid-preview-channel");

        private final String code;

        ErrorCode(String code) {
            this.code = code;
        }

        public String getCode() {
            return code;
        }
    }

    private final ErrorCode errorCode;
    private final String detail;

    public ApiVersioningException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.detail = null;
    }

    public ApiVersioningException(ErrorCode errorCode, String message, String detail) {
        super(message);
        this.errorCode = errorCode;
        this.detail = detail;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public String getDetail() {
        return detail;
    }

    public boolean hasDetail() {
        return detail != null && !detail.isBlank();
    }
}
