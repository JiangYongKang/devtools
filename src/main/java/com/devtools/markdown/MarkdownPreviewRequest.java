package com.devtools.markdown;

public record MarkdownPreviewRequest(
        String markdownSource,
        String summaryMode
) {
}
