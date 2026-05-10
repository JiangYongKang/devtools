package com.devtools.service.timestamp;

public record DateTimeResult(
        String formattedDateTime,
        String timezoneId,
        String formatPattern,
        int year,
        int month,
        int day,
        int hour,
        int minute,
        int second
) {}
