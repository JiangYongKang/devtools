package com.devtools.graphqlfmt;

public record GraphqlFmtResult(
        String output,
        int originalSize,
        int outputSize,
        Mode mode
) {

    public enum Mode {
        FORMAT,
        COMPRESS
    }
}
