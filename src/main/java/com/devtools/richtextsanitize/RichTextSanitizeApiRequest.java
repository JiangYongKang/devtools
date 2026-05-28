package com.devtools.richtextsanitize;

/**
 * 富文本消毒单条请求 DTO。
 * 字段语义：
 * - docId: 调用方业务标识，用于 witness 对齐与审计追踪；
 * - html: 待消毒的原始 HTML 字符串；
 * - policyVersion: 期望的策略版本，与服务端不一致时抛 VERSION_MISMATCH；
 * - failOnUnknownTag: true 时未知标签导致整文拒绝，false 时仅剥离记录 witness；
 * - failOnNestedDepth: true 时嵌套超限导致整文拒绝，false 时从超限点开始剥离。
 */
public record RichTextSanitizeApiRequest(
        String docId,
        String html,
        String policyVersion,
        boolean failOnUnknownTag,
        boolean failOnNestedDepth
) {
}
