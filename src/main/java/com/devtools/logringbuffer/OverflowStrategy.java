package com.devtools.logringbuffer;

public enum OverflowStrategy {
    DROP_NEWEST,
    DROP_OLDEST,
    MERGE_SAME_FINGERPRINT
}
