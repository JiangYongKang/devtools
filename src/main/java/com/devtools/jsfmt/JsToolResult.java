package com.devtools.jsfmt;

public record JsToolResult(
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
