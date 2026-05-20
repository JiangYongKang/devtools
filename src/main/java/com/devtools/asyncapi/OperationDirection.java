package com.devtools.asyncapi;

public enum OperationDirection {
    PUBLISH,
    SUBSCRIBE,
    UNKNOWN;

    public static OperationDirection fromString(String value) {
        if (value == null) return UNKNOWN;
        try {
            return valueOf(value.toUpperCase());
        } catch (IllegalArgumentException e) {
            return UNKNOWN;
        }
    }
}
