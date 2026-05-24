package com.devtools.sqlparam;

/**
 * SQL 参数化识别统一异常。
 * 错误码定义与 HTTP 状态码映射在此单源声明。
 * 与任务 018 SQL 排版职责差异：本任务错误码空间独立，不复用 018 的 PARSE_FAILED 等。
 */
public class SqlParamException extends RuntimeException {

    public enum ErrorCode {
        NULL_INPUT,
        EMPTY_INPUT,
        INPUT_TOO_LARGE,
        DEPTH_EXCEEDED,
        DIALECT_NOT_SUPPORTED,
        PARSE_FAILED,
        BATCH_TOO_LARGE,
        TRUNCATED_STRING,
        LOW_CONFIDENCE_WARNING
    }

    private final ErrorCode errorCode;
    private final String detail;

    public SqlParamException(ErrorCode errorCode, String message, String detail) {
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
}
