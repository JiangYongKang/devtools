package com.devtools.cron;

import java.util.List;

public record CronExplainResult(
        String originalExpression,
        int fieldCount,
        String description,
        String secondsDescription,
        String minutesDescription,
        String hoursDescription,
        String dayOfMonthDescription,
        String monthDescription,
        String dayOfWeekDescription,
        List<String> nextTriggerTimes
) {
}
