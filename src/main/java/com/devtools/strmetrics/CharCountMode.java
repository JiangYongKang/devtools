package com.devtools.strmetrics;

public enum CharCountMode {

    CODE_POINTS,
    EXTENDED_GRAPHEME_CLUSTERS;

    public static CharCountMode defaultMode() {
        return CODE_POINTS;
    }
}
