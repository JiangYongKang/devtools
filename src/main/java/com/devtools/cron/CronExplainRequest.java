package com.devtools.cron;

public record CronExplainRequest(
        String expression,
        String timezoneId,
        String language,
        Boolean expandSteps,
        Boolean includeNextTriggers,
        Integer nextTriggerCount
) {

    public static final String LANGUAGE_ZH = "ZH";
    public static final String LANGUAGE_EN = "EN";

    public static CronExplainRequest of(String expression) {
        return new CronExplainRequest(expression, null, LANGUAGE_ZH, false, false, null);
    }

    public static CronExplainRequest of(String expression, String timezoneId) {
        return new CronExplainRequest(expression, timezoneId, LANGUAGE_ZH, false, false, null);
    }
}
