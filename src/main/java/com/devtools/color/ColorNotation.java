package com.devtools.color;

public enum ColorNotation {

    HEX("hex"),
    RGB("rgb"),
    RGBA("rgba"),
    HSL("hsl"),
    HSLA("hsla");

    private final String value;

    ColorNotation(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }

    public static ColorNotation fromValue(String value) {
        if (value == null) {
            return null;
        }
        for (ColorNotation notation : values()) {
            if (notation.value.equalsIgnoreCase(value)) {
                return notation;
            }
        }
        return null;
    }

    public boolean hasAlpha() {
        return this == RGBA || this == HSLA;
    }
}
