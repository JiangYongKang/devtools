package com.devtools.openapifmt;

public record Diagnostic(
        Severity severity,
        String code,
        String message,
        String detail,
        String jsonPath,
        Integer fileIndex
) {

    public static Diagnostic error(String code, String message, String detail, String jsonPath) {
        return new Diagnostic(Severity.ERROR, code, message, detail, jsonPath, null);
    }

    public static Diagnostic error(String code, String message, String detail, String jsonPath, int fileIndex) {
        return new Diagnostic(Severity.ERROR, code, message, detail, jsonPath, fileIndex);
    }

    public static Diagnostic warning(String code, String message, String detail, String jsonPath) {
        return new Diagnostic(Severity.WARNING, code, message, detail, jsonPath, null);
    }

    public static Diagnostic warning(String code, String message, String detail, String jsonPath, int fileIndex) {
        return new Diagnostic(Severity.WARNING, code, message, detail, jsonPath, fileIndex);
    }

    public static Diagnostic info(String code, String message, String detail, String jsonPath) {
        return new Diagnostic(Severity.INFO, code, message, detail, jsonPath, null);
    }
}
