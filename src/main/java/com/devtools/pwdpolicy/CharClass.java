package com.devtools.pwdpolicy;

public enum CharClass {

    UPPERCASE("upper", "A-Z", 26),
    LOWERCASE("lower", "a-z", 26),
    DIGIT("digit", "0-9", 10),
    SYMBOL("symbol", "!@#$%^&*()-_=+[]{}|;:,.<>?/~`", 30),
    ASCII_PRINTABLE("ascii_printable", "ASCII printable except space", 94);

    private final String code;
    private final String description;
    private final int cardinality;

    CharClass(String code, String description, int cardinality) {
        this.code = code;
        this.description = description;
        this.cardinality = cardinality;
    }

    public String getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }

    public int getCardinality() {
        return cardinality;
    }

    public static CharClass fromCode(String code) {
        if (code == null) return null;
        for (CharClass cls : values()) {
            if (cls.code.equalsIgnoreCase(code)) {
                return cls;
            }
        }
        return null;
    }
}
