package com.devtools.markdown;

public record MarkdownErrorResponse(
        boolean success,
        String errorCode,
        String errorMessage
) {
    public static MarkdownErrorResponse of(String errorCode, String errorMessage) {
        return new MarkdownErrorResponse(false, errorCode, errorMessage);
    }
}
