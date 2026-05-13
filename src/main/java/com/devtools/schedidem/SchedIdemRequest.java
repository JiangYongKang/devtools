package com.devtools.schedidem;

public record SchedIdemRequest(
        String triggerKey,
        String scheduleExpression,
        String expressionVersion,
        String idemSalt,
        Integer windowSeconds,
        Integer missToleranceSeconds,
        String timezoneId,
        String planVersion
) {

    public static SchedIdemRequest of(String triggerKey, String scheduleExpression, String expressionVersion) {
        return new SchedIdemRequest(triggerKey, scheduleExpression, expressionVersion, null, null, null, null, null);
    }

    public int getWindowSecondsOrDefault() {
        if (windowSeconds == null) {
            return SchedIdemConfig.DEFAULT_WINDOW_SECONDS;
        }
        return windowSeconds;
    }

    public int getMissToleranceSecondsOrDefault() {
        if (missToleranceSeconds == null) {
            return SchedIdemConfig.DEFAULT_MISS_TOLERANCE_SECONDS;
        }
        return missToleranceSeconds;
    }
}
