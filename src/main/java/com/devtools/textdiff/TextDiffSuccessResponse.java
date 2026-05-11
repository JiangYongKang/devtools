package com.devtools.textdiff;

public record TextDiffSuccessResponse(
    boolean success,
    TextDiffApiResult data,
    String errorCode,
    String errorMessage
) {
    public static TextDiffSuccessResponse create(TextDiffApiResult data) {
        return new TextDiffSuccessResponse(true, data, null, null);
    }
}
