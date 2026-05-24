package com.devtools.flinksql;

/**
 * Flink SQL 窗口语义分析异常。
 * 错误码与 DOC 错误体字段对齐；warning 与 error 通过 severity 字段区分，禁止混为同一级别。
 * 与任务 018 SQL 排版、189 Spark SQL 的异常体系独立，不跨包复写对方错误码语义。
 */
public class FlinkSqlException extends RuntimeException {

    public enum ErrorCode {
        INVALID_FORMAT,
        PARSE_FAILED,
        SIZE_REJECTED,
        DIALECT_NOT_SUPPORTED,
        WINDOW_SEMANTICS_MISSING
    }

    private final ErrorCode errorCode;
    private final String detail;

    /**
     * 中文说明：构造异常。
     * @param errorCode 错误码，与 DOC 字段表对齐
     * @param message   简要错误信息
     * @param detail    详细错误信息，用于 on-call 定位
     */
    public FlinkSqlException(ErrorCode errorCode, String message, String detail) {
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
