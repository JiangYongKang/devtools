package com.devtools.sparksqlfmt;

/**
 * Spark SQL 格式化自定义异常。
 * 包含错误码、用户可读消息与内部诊断信息。
 *
 * 与任务 018/190 差异：
 * - 新增 UNSUPPORTED_SPARK_CLAUSE 错误码，用于 LATERAL VIEW 等 Spark 扩展子句警告。
 * - 新增 CTE_CHAIN_TOO_LONG 警告级别错误，仅记录不拒绝。
 * - 不跨包复写 018 的 SqlBeautyException 或 190 的异常体系。
 */
public class SparkSqlFmtException extends RuntimeException {

    public enum ErrorCode {
        NULL_INPUT,
        EMPTY_INPUT,
        FRAGMENT_TOO_LARGE,
        NESTING_TOO_DEEP,
        BATCH_TOO_LARGE,
        UNTERMINATED_STRING,
        UNTERMINATED_COMMENT,
        UNTERMINATED_BACKTICK,
        UNMATCHED_PAREN,
        PARSE_FAILED,
        UNSUPPORTED_SPARK_CLAUSE,
        INVALID_KEYWORD_CASE,
        INVALID_INDENT_WIDTH
    }

    private final ErrorCode errorCode;
    private final String diagnostic;
    private final int line;
    private final int column;

    public SparkSqlFmtException(ErrorCode errorCode, String message, String diagnostic) {
        this(errorCode, message, diagnostic, -1, -1);
    }

    public SparkSqlFmtException(ErrorCode errorCode, String message, String diagnostic, int line, int column) {
        super(message);
        this.errorCode = errorCode;
        this.diagnostic = diagnostic;
        this.line = line;
        this.column = column;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public String getDiagnostic() {
        return diagnostic;
    }

    public int getLine() {
        return line;
    }

    public int getColumn() {
        return column;
    }
}
