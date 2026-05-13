package com.devtools.msgidem;

public enum DeadLetterReason {

    RETRY_BUDGET_EXHAUSTED,

    PROCESSING_ERROR,

    MALFORMED_KEY,

    WINDOW_OVERFLOW,

    MANUAL_MARK
}
