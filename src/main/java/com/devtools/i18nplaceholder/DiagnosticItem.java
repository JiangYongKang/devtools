package com.devtools.i18nplaceholder;

public record DiagnosticItem(
        String severity,
        String code,
        String resourceKey,
        Integer segmentIndex,
        String message,
        String detail
) {
    public static DiagnosticItem error(String code, String resourceKey, Integer segmentIndex, String message) {
        return new DiagnosticItem("ERROR", code, resourceKey, segmentIndex, message, null);
    }

    public static DiagnosticItem error(String code, String resourceKey, Integer segmentIndex, String message, String detail) {
        return new DiagnosticItem("ERROR", code, resourceKey, segmentIndex, message, detail);
    }

    public static DiagnosticItem warning(String code, String resourceKey, Integer segmentIndex, String message) {
        return new DiagnosticItem("WARNING", code, resourceKey, segmentIndex, message, null);
    }

    public static DiagnosticItem info(String code, String resourceKey, Integer segmentIndex, String message) {
        return new DiagnosticItem("INFO", code, resourceKey, segmentIndex, message, null);
    }
}
