package com.devtools.color;

public enum RoundingMode {

    ROUND("round"),
    FLOOR("floor"),
    CEIL("ceil"),
    TRUNCATE("truncate");

    private final String value;

    RoundingMode(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }

    public static RoundingMode fromValue(String value) {
        if (value == null) {
            return ROUND;
        }
        for (RoundingMode mode : values()) {
            if (mode.value.equalsIgnoreCase(value)) {
                return mode;
            }
        }
        return ROUND;
    }
}
