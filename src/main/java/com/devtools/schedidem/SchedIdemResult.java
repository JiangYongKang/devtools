package com.devtools.schedidem;

import java.time.Instant;
import java.util.List;

public record SchedIdemResult(
        String triggerKey,
        String scheduleExpression,
        String expressionVersion,
        String idemSalt,
        String triggerState,
        Instant evaluatedAt,
        Instant targetFireTime,
        Instant windowStart,
        Instant windowEnd,
        boolean shouldFire,
        boolean isMissed,
        boolean hasConflict,
        List<TriggerRecord> history,
        String hintSummary
) {

    public static final String STATE_OK = "OK";
    public static final String STATE_MISSED = "MISSED";
    public static final String STATE_CONFLICT = "CONFLICT";
    public static final String STATE_DUPLICATE = "DUPLICATE";

    public record TriggerRecord(
            String instanceId,
            Instant acquiredAt,
            Instant targetFireTime,
            String triggerKey,
            String idemSalt
    ) {
    }
}
