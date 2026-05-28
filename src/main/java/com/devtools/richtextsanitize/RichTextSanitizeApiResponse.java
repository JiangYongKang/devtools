package com.devtools.richtextsanitize;

import java.util.List;

/**
 * 富文本消毒单条响应 DTO。
 * 字段语义：
 * - docId: 回传请求的 docId；
 * - policyVersion: 实际使用的策略版本，用于调用方校验；
 * - whitelistVersion: 实际使用的白名单版本；
 * - sanitizedHtml: 消毒后的 HTML；整文拒绝时为空字符串；
 * - summary: 消毒后纯文本摘要占位，最大 200 字符；
 * - success: true 表示未触发 failOn* 硬拒绝；false 表示整文拒绝；
 * - strippedCount: 被剥离的危险标签/属性总数；0 表示完全通过；
 * - witnessTruncated: witness 列表是否因超限被截断；
 * - witnesses: 剥离 witness 列表，按出现顺序排序；
 * - unknownTags: 未知标签名集合（去重）。
 */
public record RichTextSanitizeApiResponse(
        String docId,
        String policyVersion,
        String whitelistVersion,
        String sanitizedHtml,
        String summary,
        boolean success,
        int strippedCount,
        boolean witnessTruncated,
        List<StrippedWitness> witnesses,
        List<String> unknownTags
) {

    /**
     * 剥离 witness 记录。
     * 类型：DANGEROUS_TAG / UNKNOWN_TAG / DANGEROUS_ATTR / UNSAFE_URL / NESTING_OVERFLOW
     * 级别：HIGH（脚本等高危）/ MEDIUM（未知标签）/ LOW（普通属性）
     */
    public record StrippedWitness(
            String type,
            String severity,
            String tagName,
            String attrName,
            String message,
            int depth
    ) {
    }
}
