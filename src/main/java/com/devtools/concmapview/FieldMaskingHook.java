package com.devtools.concmapview;

@FunctionalInterface
public interface FieldMaskingHook {
    String mask(String key, String value);

    static FieldMaskingHook defaultMask() {
        return (key, value) -> value == null ? null : "***";
    }

    static FieldMaskingHook noOp() {
        return (key, value) -> value;
    }

    static FieldMaskingHook partialMask(int visibleChars) {
        return (key, value) -> {
            if (value == null) return null;
            if (value.length() <= visibleChars) return value;
            return value.substring(0, visibleChars) + "***";
        };
    }
}
