package com.devtools.msgidem;

import java.time.Instant;

public record MsgIdemResult(
        String compositeKey,
        MsgIdemState state,
        Instant firstSeenAt,
        Instant lastAttemptAt,
        int retryCount,
        int remainingBudget,
        DeadLetterReason deadLetterReason,
        String errorMessage
) {

    public boolean isFinalState() {
        return state == MsgIdemState.SUCCESS
                || state == MsgIdemState.DEAD_LETTER
                || state == MsgIdemState.DUPLICATE_SUCCESS;
    }

    public boolean shouldProcess() {
        return state == MsgIdemState.PROCESSING || state == MsgIdemState.RETRYING;
    }
}
