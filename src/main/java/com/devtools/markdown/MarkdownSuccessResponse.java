package com.devtools.markdown;

public record MarkdownSuccessResponse(
        boolean success,
        MarkdownApiResult data
) {
    public static MarkdownSuccessResponse of(MarkdownApiResult data) {
        return new MarkdownSuccessResponse(true, data);
    }
}
