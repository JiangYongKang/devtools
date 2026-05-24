package com.devtools.nosqlfmt;

/**
 * NoSQL 格式化异常。
 * 包含错误码、用户消息与调试详情，用于与 DOC 错误体字段对齐。
 *
 * 与任务 019 YAML/JSON 互转、185 Mongo 聚合管道的异常体系差异：
 * - 019 使用 YAML_PARSE_FAILED / JSON_PARSE_FAILED；本任务使用 SYNTAX_ERROR。
 * - 185 使用 STAGE_UNKNOWN / REFERENCE_FAILED；本任务使用 UNKNOWN_OPERATOR。
 * - 三包禁止跨包复写错误码语义。
 */
public class NoSqlFmtException extends RuntimeException {

    /**
     * 错误码枚举。
     * 与 DOC 错误体字段一一对应，用于机读自动化。
     */
    public enum ErrorCode {
        SYNTAX_ERROR,
        DEPTH_EXCEEDED,
        SIZE_REJECTED,
        TRAILING_COMMA,
        INVALID_FORMAT
    }

    private final ErrorCode errorCode;
    private final String userMessage;
    private final String debugDetail;

    /**
     * 中文说明：构造 NoSQL 格式化异常。
     *
     * @param errorCode    错误码枚举
     * @param userMessage  用户可读消息
     * @param debugDetail  调试详情（用于开发，不暴露给终端用户）
     */
    public NoSqlFmtException(ErrorCode errorCode, String userMessage, String debugDetail) {
        super(userMessage);
        this.errorCode = errorCode;
        this.userMessage = userMessage;
        this.debugDetail = debugDetail;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public String getUserMessage() {
        return userMessage;
    }

    public String getDebugDetail() {
        return debugDetail;
    }
}
