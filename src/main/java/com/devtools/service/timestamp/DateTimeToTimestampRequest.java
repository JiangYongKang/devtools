package com.devtools.service.timestamp;

public record DateTimeToTimestampRequest(
        String dateTimeString,
        String timezoneId,
        TimestampFormatPattern formatPattern,
        TimestampGranularity targetGranularity
) {}
