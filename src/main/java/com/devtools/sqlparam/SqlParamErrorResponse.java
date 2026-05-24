package com.devtools.sqlparam;

/**
 * 错误响应体。字段顺序稳定，便于安全闸门统一处理。
 */
public record SqlParamErrorResponse(
        boolean success,
        String errorCode,
        String errorMessage,
        String detail) {

    static SqlParamErrorResponse of(SqlParamException ex) {
        return new SqlParamErrorResponse(
                false,
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDetail());
    }
}
