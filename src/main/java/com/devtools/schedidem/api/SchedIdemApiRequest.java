package com.devtools.schedidem.api;

public record SchedIdemApiRequest(
        String triggerKey,
        String scheduleExpression,
        String expressionVersion,
        String idemSalt,
        Integer windowSeconds,
        Integer missToleranceSeconds,
        String timezoneId,
        String planVersion
) {
}
