package com.devtools.strmetrics;

public enum LineSeparatorMode {

    LF_ONLY,
    CRLF_AS_LF,
    SEPARATE_CR_LF;

    public static LineSeparatorMode defaultMode() {
        return LF_ONLY;
    }
}
