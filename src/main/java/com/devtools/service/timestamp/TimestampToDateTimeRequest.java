package com.devtools.service.timestamp;

public record TimestampToDateTimeRequest(
        long timestamp,
        TimestampGranularity granularity,
        String timezoneId,
        TimestampFormatPattern formatPattern
) {}
