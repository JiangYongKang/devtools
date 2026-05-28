package com.devtools.richtextsanitize;

/**
 * 富文本消毒错误响应 DTO。
 * 与 DOC 字段表对齐：success=false，errorCode、message、detail 三个必填字段。
 * 错误码：
 * - INVALID_FORMAT: 请求格式错误
 * - SIZE_REJECTED: 文档过大或批量条数超限
 * - VERSION_MISMATCH: 策略版本冲突
 * - NESTING_BLOCKED: 嵌套超限且 failOnNestedDepth=true
 * - UNKNOWN_TAG_BLOCKED: 未知标签且 failOnUnknownTag=true
 * - DOCUMENT_TRUNCATED: 文档字节超限被截断
 */
public record RichTextSanitizeErrorResponse(
        boolean success,
        String errorCode,
        String message,
        String policyVersion,
        String detail
) {

    static RichTextSanitizeErrorResponse of(RichTextSanitizeException ex) {
        return new RichTextSanitizeErrorResponse(
                false,
                ex.getErrorCode().name(),
                ex.getMessage(),
                RichTextSanitizeLimits.POLICY_VERSION,
                ex.getDetail()
        );
    }
}
