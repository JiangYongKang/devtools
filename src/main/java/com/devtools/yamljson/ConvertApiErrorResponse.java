package com.devtools.yamljson;

public record ConvertApiErrorResponse(
        boolean success,
        String errorCode,
        String errorMessage,
        int line,
        int column,
        String jsonPath,
        String version
) {
    public static ConvertApiErrorResponse create(String errorCode, String errorMessage, int line, int column, String jsonPath) {
        return new ConvertApiErrorResponse(false, errorCode, errorMessage, line, column, jsonPath, "1.0.0");
    }

    public static ConvertApiErrorResponse create(String errorCode, String errorMessage, String jsonPath) {
        return new ConvertApiErrorResponse(false, errorCode, errorMessage, 0, 0, jsonPath, "1.0.0");
    }
}
