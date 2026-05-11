package com.devtools.markdown;

public record MarkdownPreviewResult(
        String sourceSummary,
        String previewHtml,
        String securityPolicyVersion,
        String sanitizationNotes,
        long sourceLength,
        long renderedLength
) {
}
