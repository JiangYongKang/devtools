package com.devtools.qrcode;

public enum QrCodeErrorLevel {

    L(7),
    M(15),
    Q(25),
    H(30);

    private final int percent;

    QrCodeErrorLevel(int percent) {
        this.percent = percent;
    }

    public int percent() {
        return percent;
    }

    public static QrCodeErrorLevel fromName(String name) {
        if (name == null) {
            return M;
        }
        String upper = name.trim().toUpperCase();
        for (QrCodeErrorLevel level : values()) {
            if (level.name().equals(upper)) {
                return level;
            }
        }
        throw new IllegalArgumentException("Unknown error level: " + name);
    }
}
