package com.devtools.apiversioning;

public enum VersionStatus {

    ACTIVE("active"),
    DEPRECATED_WARNING("deprecated-warning"),
    DEPRECATED_REJECT("deprecated-reject");

    private final String code;

    VersionStatus(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }

    public boolean isRejected() {
        return this == DEPRECATED_REJECT;
    }

    public boolean isWarning() {
        return this == DEPRECATED_WARNING;
    }

    public boolean isActive() {
        return this == ACTIVE;
    }
}
