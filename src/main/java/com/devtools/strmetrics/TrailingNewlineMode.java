package com.devtools.strmetrics;

public enum TrailingNewlineMode {

    COUNT_AS_LINE,
    IGNORE_TRAILING;

    public static TrailingNewlineMode defaultMode() {
        return COUNT_AS_LINE;
    }
}
