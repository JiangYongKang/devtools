package com.devtools.richtextsanitize;

import java.util.List;

/**
 * 富文本消毒批量响应 DTO。
 * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
 * 整体 success=true 当且仅当无失败项。
 */
public record RichTextSanitizeBatchApiResponse(
        List<RichTextSanitizeApiResponse> results,
        List<BatchFailure> partialFailures,
        boolean success
) {

    /**
     * 批量失败项记录。
     */
    public record BatchFailure(
            int index,
            String errorCode,
            String message
    ) {
    }
}
