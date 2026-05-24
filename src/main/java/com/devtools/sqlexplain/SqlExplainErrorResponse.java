package com.devtools.sqlexplain;

/**
 * SQL 执行计划分析错误响应。
 * 与任务 018/181 的错误响应隔离，不跨包复用。
 */
public record SqlExplainErrorResponse(
        boolean success,
        String errorCode,
        String errorMessage,
        String detail) {

    public static SqlExplainErrorResponse of(SqlExplainException ex) {
        return new SqlExplainErrorResponse(
                false,
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDetail());
    }
}
