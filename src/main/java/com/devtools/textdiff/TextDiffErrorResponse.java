package com.devtools.textdiff;

public record TextDiffErrorResponse(
    boolean success,
    TextDiffApiResult data,
    String errorCode,
    String errorMessage
) {
    public static TextDiffErrorResponse create(String errorCode, String errorMessage) {
        return new TextDiffErrorResponse(false, null, errorCode, errorMessage);
    }
}
