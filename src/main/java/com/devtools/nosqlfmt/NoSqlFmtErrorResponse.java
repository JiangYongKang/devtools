package com.devtools.nosqlfmt;

/**
 * NoSQL 格式化错误响应体。
 * 与 DOC 错误体字段一一对应，便于 PR 闸门与自动化解析。
 *
 * warning 与 error 分离，严重级别通过 severity 字段区分，禁止混为同一输出而不带级别。
 */
public record NoSqlFmtErrorResponse(
        String code,
        String severity,
        String message,
        String debugDetail) {

    /**
     * 中文说明：从异常构造错误响应。
     * severity 映射规则：
     * - SYNTAX_ERROR, DEPTH_EXCEEDED, SIZE_REJECTED, INVALID_FORMAT → ERROR
     * - TRAILING_COMMA → WARNING（静默删除但记录警告计数）
     */
    public static NoSqlFmtErrorResponse of(NoSqlFmtException ex) {
        String severity = switch (ex.getErrorCode()) {
            case SYNTAX_ERROR, DEPTH_EXCEEDED, SIZE_REJECTED, INVALID_FORMAT -> "ERROR";
            case TRAILING_COMMA -> "WARNING";
        };
        return new NoSqlFmtErrorResponse(
                ex.getErrorCode().name(),
                severity,
                ex.getUserMessage(),
                ex.getDebugDetail());
    }
}
