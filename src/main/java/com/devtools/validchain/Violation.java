package com.devtools.validchain;

public record Violation(
        String fieldName,
        String ruleId,
        String errorCode,
        String message,
        int executionOrder
) {
    public static Violation of(String fieldName, String ruleId, String errorCode, String message, int executionOrder) {
        return new Violation(fieldName, ruleId, errorCode, message, executionOrder);
    }

    public String dedupKey() {
        return fieldName + ":" + errorCode;
    }
}
