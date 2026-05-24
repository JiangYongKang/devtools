package com.devtools.gqlbind;

/**
 * GraphQL 变量绑定检查错误响应体。
 * 与 DOC 错误体字段表一一对应；detail 字段仅在开发环境返回，生产环境为 null。
 */
public record GqlBindErrorResponse(
        String errorCode,
        String message,
        String detail) {

    /**
     * 中文说明：从异常构造错误响应。
     * detail 原样透传，生产环境 Gateway 层可选择性剥离。
     */
    public static GqlBindErrorResponse of(GqlBindException ex) {
        return new GqlBindErrorResponse(
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDetail());
    }
}
