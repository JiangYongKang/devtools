package com.devtools.markdown;

public record MarkdownApiResult(
        String sourceSummary,
        String previewHtml,
        String securityPolicyVersion,
        String sanitizationNotes,
        long sourceLength,
        long renderedLength
) {
}
