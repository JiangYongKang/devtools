package com.devtools.lorem;

public enum LoremCountMode {
    CHARS_ONLY,
    CHARS_WITH_SPACES;

    public static LoremCountMode defaultMode() {
        return CHARS_ONLY;
    }
}
