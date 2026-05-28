package com.devtools.richtextsanitize;

/**
 * 富文本消毒异常。
 * 与错误体一一对应，Controller 负责映射到 HTTP 状态码。
 *
 * 错误码语义：
 * - INVALID_FORMAT: 请求体为空或必填字段缺失
 * - SIZE_REJECTED: 单文档字节超限或批量条数超限
 * - VERSION_MISMATCH: 请求的 policyVersion 与服务端不一致
 * - NESTING_BLOCKED: 嵌套超限且 failOnNestedDepth=true
 * - UNKNOWN_TAG_BLOCKED: 存在未知标签且 failOnUnknownTag=true
 * - DOCUMENT_TRUNCATED: 文档字节超限被截断（仅在 strict 模式下抛出）
 */
public class RichTextSanitizeException extends RuntimeException {

    public enum ErrorCode {
        INVALID_FORMAT,
        SIZE_REJECTED,
        VERSION_MISMATCH,
        NESTING_BLOCKED,
        UNKNOWN_TAG_BLOCKED,
        DOCUMENT_TRUNCATED
    }

    private final ErrorCode errorCode;
    private final String detail;

    public RichTextSanitizeException(ErrorCode errorCode, String message, String detail) {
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
