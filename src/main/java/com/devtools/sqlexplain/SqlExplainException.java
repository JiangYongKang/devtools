package com.devtools.sqlexplain;

/**
 * SQL 执行计划分析异常。
 * 包含错误码、用户可见消息与内部详情。
 * 与任务 018/181 的异常类隔离，不跨包复用。
 */
public class SqlExplainException extends RuntimeException {

    private final ErrorCode errorCode;
    private final String detail;

    public SqlExplainException(ErrorCode errorCode, String message, String detail) {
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
        NULL_INPUT,
        EMPTY_INPUT,
        INVALID_FORMAT,
        UNKNOWN_DIALECT,
        FORMAT_UNKNOWN,
        NODES_EXCEEDED,
        PLAN_TRUNCATED,
        BATCH_TOO_LARGE,
        PARSE_FAILED
    }
}
