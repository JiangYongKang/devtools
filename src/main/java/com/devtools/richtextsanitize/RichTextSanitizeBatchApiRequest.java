package com.devtools.richtextsanitize;

import java.util.List;

/**
 * 富文本消毒批量请求 DTO。
 * items 最大条数由 RichTextSanitizeLimits.MAX_BATCH_ITEMS 限制。
 */
public record RichTextSanitizeBatchApiRequest(
        List<RichTextSanitizeApiRequest> items
) {
}
