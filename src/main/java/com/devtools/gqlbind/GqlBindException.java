package com.devtools.gqlbind;

/**
 * GraphQL 变量绑定检查异常。
 * 包含错误码、用户消息与内部详情；详情不对外暴露，仅用于日志。
 *
 * 与任务 030、109 的异常无复用关系，三包独立定义。
 */
public class GqlBindException extends RuntimeException {

    public enum ErrorCode {
        INVALID_FORMAT,
        PARSE_ERROR,
        SIZE_REJECTED,
        UNDEFINED_VARIABLE,
        DUPLICATE_OPERATION,
        UNSUPPORTED_CONSTRUCT
    }

    private final ErrorCode errorCode;
    private final String detail;

    /**
     * 中文说明：构造异常。
     * detail 用于日志诊断，不包含在对外错误响应的 message 中。
     */
    public GqlBindException(ErrorCode errorCode, String message, String detail) {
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
