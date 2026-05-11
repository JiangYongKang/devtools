package com.devtools.color;

public enum ClampingMode {

    CLAMP("clamp"),
    REJECT("reject");

    private final String value;

    ClampingMode(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }

    public static ClampingMode fromValue(String value) {
        if (value == null) {
            return CLAMP;
        }
        for (ClampingMode mode : values()) {
            if (mode.value.equalsIgnoreCase(value)) {
                return mode;
            }
        }
        return CLAMP;
    }
}
