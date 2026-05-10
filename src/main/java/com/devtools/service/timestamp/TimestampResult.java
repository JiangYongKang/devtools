package com.devtools.service.timestamp;

public record TimestampResult(
        long timestamp,
        TimestampGranularity granularity,
        String originalDateTimeString,
        String timezoneId
) {}
