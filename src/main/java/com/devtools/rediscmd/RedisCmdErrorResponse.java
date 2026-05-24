package com.devtools.rediscmd;

/**
 * Redis 命令分析错误响应 DTO。
 * 与 Controller 异常处理器一一对应；错误码在 DOC 中锁定。
 */
public record RedisCmdErrorResponse(
        boolean success,
        String errorCode,
        String message,
        String detail) {

    /**
     * 中文说明：从异常构造错误响应。
     * success 始终为 false，便于客户端统一判定。
     */
    public static RedisCmdErrorResponse of(RedisCmdException ex) {
        return new RedisCmdErrorResponse(
                false,
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDetail());
    }
}
