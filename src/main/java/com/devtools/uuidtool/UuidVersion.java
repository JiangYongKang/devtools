package com.devtools.uuidtool;

public enum UuidVersion {
    VERSION_1(1, "时间戳+MAC地址"),
    VERSION_4(4, "随机数"),
    NIL(0, "全零");

    private final int version;
    private final String description;

    UuidVersion(int version, String description) {
        this.version = version;
        this.description = description;
    }

    public int getVersion() {
        return version;
    }

    public String getDescription() {
        return description;
    }

    public static UuidVersion fromVersion(int version) {
        for (UuidVersion v : values()) {
            if (v.version == version) {
                return v;
            }
        }
        return null;
    }
}
