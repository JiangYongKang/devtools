package com.devtools.openapifmt;

public class OpenApiFormatException extends RuntimeException {

    private final ErrorCode errorCode;
    private final String detail;

    public OpenApiFormatException(ErrorCode errorCode, String message, String detail) {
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

    public enum ErrorCode {
        INVALID_JSON,
        INVALID_YAML,
        UNRESOLVED_REF,
        CYCLIC_REF,
        NODE_LIMIT_EXCEEDED,
        PATH_DEPTH_EXCEEDED,
        BATCH_LIMIT_EXCEEDED,
        REF_DEPTH_EXCEEDED,
        UNSUPPORTED_VERSION,
        PARSING_ERROR
    }
}
