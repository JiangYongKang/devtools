package com.devtools.service.timestamp;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

@Service
public class TimestampConversionService {

    private static final String ERROR_CODE_INVALID_TIMEZONE = "INVALID_TIMEZONE";
    private static final String ERROR_CODE_INVALID_FORMAT_PATTERN = "INVALID_FORMAT_PATTERN";
    private static final String ERROR_CODE_PARSE_FAILED = "PARSE_FAILED";
    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";

    public DateTimeResult convertTimestampToDateTime(TimestampToDateTimeRequest request) {
        validateRequest(request);

        Instant instant = toInstant(request.timestamp(), request.granularity());
        ZoneId zoneId = resolveTimezone(request.timezoneId());
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern(request.formatPattern().getJavaDateTimePattern());

        ZonedDateTime zonedDateTime = ZonedDateTime.ofInstant(instant, zoneId);
        String formattedDateTime = formatter.format(zonedDateTime);

        return new DateTimeResult(
                formattedDateTime,
                zoneId.getId(),
                request.formatPattern().getDisplayPattern(),
                zonedDateTime.getYear(),
                zonedDateTime.getMonthValue(),
                zonedDateTime.getDayOfMonth(),
                zonedDateTime.getHour(),
                zonedDateTime.getMinute(),
                zonedDateTime.getSecond()
        );
    }

    public TimestampResult convertDateTimeToTimestamp(DateTimeToTimestampRequest request) {
        validateRequest(request);

        ZoneId zoneId = resolveTimezone(request.timezoneId());
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern(request.formatPattern().getJavaDateTimePattern());

        LocalDateTime localDateTime;
        try {
            localDateTime = LocalDateTime.parse(request.dateTimeString(), formatter);
        } catch (DateTimeParseException e) {
            throw new TimestampConversionException(
                    ERROR_CODE_PARSE_FAILED,
                    "Failed to parse date time string: " + request.dateTimeString() + ", format: " + request.formatPattern().getDisplayPattern(),
                    e
            );
        }

        ZonedDateTime zonedDateTime = ZonedDateTime.of(localDateTime, zoneId);
        Instant instant = zonedDateTime.toInstant();
        long timestamp = toTimestamp(instant, request.targetGranularity());

        return new TimestampResult(
                timestamp,
                request.targetGranularity(),
                request.dateTimeString(),
                zoneId.getId()
        );
    }

    public BatchResult<DateTimeResult> batchConvertTimestampToDateTime(BatchTimestampToDateTimeRequest request) {
        List<BatchResult.BatchResultItem<DateTimeResult>> items = new ArrayList<>();
        int successCount = 0;
        int failureCount = 0;

        for (int i = 0; i < request.items().size(); i++) {
            TimestampToDateTimeRequest itemRequest = request.items().get(i);
            try {
                DateTimeResult result = convertTimestampToDateTime(itemRequest);
                items.add(new BatchResult.BatchResultItem<>(i, true, result, null, null));
                successCount++;
            } catch (TimestampConversionException e) {
                items.add(new BatchResult.BatchResultItem<>(i, false, null, e.getErrorCode(), e.getMessage()));
                failureCount++;
                if (request.failFast()) {
                    break;
                }
            }
        }

        return new BatchResult<>(
                failureCount == 0,
                request.items().size(),
                successCount,
                failureCount,
                items
        );
    }

    public BatchResult<TimestampResult> batchConvertDateTimeToTimestamp(BatchDateTimeToTimestampRequest request) {
        List<BatchResult.BatchResultItem<TimestampResult>> items = new ArrayList<>();
        int successCount = 0;
        int failureCount = 0;

        for (int i = 0; i < request.items().size(); i++) {
            DateTimeToTimestampRequest itemRequest = request.items().get(i);
            try {
                TimestampResult result = convertDateTimeToTimestamp(itemRequest);
                items.add(new BatchResult.BatchResultItem<>(i, true, result, null, null));
                successCount++;
            } catch (TimestampConversionException e) {
                items.add(new BatchResult.BatchResultItem<>(i, false, null, e.getErrorCode(), e.getMessage()));
                failureCount++;
                if (request.failFast()) {
                    break;
                }
            }
        }

        return new BatchResult<>(
                failureCount == 0,
                request.items().size(),
                successCount,
                failureCount,
                items
        );
    }

    private Instant toInstant(long timestamp, TimestampGranularity granularity) {
        return switch (granularity) {
            case SECONDS -> Instant.ofEpochSecond(timestamp);
            case MILLISECONDS -> Instant.ofEpochMilli(timestamp);
        };
    }

    private long toTimestamp(Instant instant, TimestampGranularity granularity) {
        return switch (granularity) {
            case SECONDS -> instant.getEpochSecond();
            case MILLISECONDS -> instant.toEpochMilli();
        };
    }

    private ZoneId resolveTimezone(String timezoneId) {
        if (timezoneId == null || timezoneId.isBlank()) {
            throw new TimestampConversionException(ERROR_CODE_INVALID_TIMEZONE, "Timezone identifier cannot be empty");
        }

        try {
            return ZoneId.of(timezoneId);
        } catch (Exception e) {
            throw new TimestampConversionException(ERROR_CODE_INVALID_TIMEZONE, "Invalid timezone identifier: " + timezoneId, e);
        }
    }

    private void validateRequest(TimestampToDateTimeRequest request) {
        if (request == null) {
            throw new TimestampConversionException(ERROR_CODE_NULL_INPUT, "Request object cannot be null");
        }
        if (request.granularity() == null) {
            throw new TimestampConversionException(ERROR_CODE_INVALID_FORMAT_PATTERN, "Timestamp granularity cannot be null");
        }
        if (request.formatPattern() == null) {
            throw new TimestampConversionException(ERROR_CODE_INVALID_FORMAT_PATTERN, "Format pattern cannot be null");
        }
    }

    private void validateRequest(DateTimeToTimestampRequest request) {
        if (request == null) {
            throw new TimestampConversionException(ERROR_CODE_NULL_INPUT, "Request object cannot be null");
        }
        if (request.dateTimeString() == null || request.dateTimeString().isBlank()) {
            throw new TimestampConversionException(ERROR_CODE_NULL_INPUT, "Date time string cannot be empty");
        }
        if (request.formatPattern() == null) {
            throw new TimestampConversionException(ERROR_CODE_INVALID_FORMAT_PATTERN, "Format pattern cannot be null");
        }
        if (request.targetGranularity() == null) {
            throw new TimestampConversionException(ERROR_CODE_INVALID_FORMAT_PATTERN, "Target granularity cannot be null");
        }
    }
}
