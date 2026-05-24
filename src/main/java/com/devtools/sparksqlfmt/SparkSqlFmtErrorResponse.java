package com.devtools.sparksqlfmt;

/**
 * Spark SQL 格式化错误响应体。
 * 统一错误格式，便于调用方处理。
 */
public record SparkSqlFmtErrorResponse(
        boolean success,
        String errorCode,
        String errorMessage,
        String diagnostic,
        int line,
        int column) {

    /**
     * 中文说明：从异常构造错误响应。
     */
    public static SparkSqlFmtErrorResponse of(SparkSqlFmtException ex) {
        return new SparkSqlFmtErrorResponse(
                false,
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDiagnostic(),
                ex.getLine(),
                ex.getColumn());
    }
}
