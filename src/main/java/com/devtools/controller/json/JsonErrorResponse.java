package com.devtools.controller.json;

public record JsonErrorResponse(
        boolean success,
        String errorCode,
        String errorMessage,
        String nodePath
) {
    public static JsonErrorResponse create(String errorCode, String errorMessage, String nodePath) {
        return new JsonErrorResponse(false, errorCode, errorMessage, nodePath);
    }
}
