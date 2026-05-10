package com.devtools.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.service.timestamp.BatchDateTimeToTimestampRequest;
import com.devtools.service.timestamp.BatchResult;
import com.devtools.service.timestamp.BatchTimestampToDateTimeRequest;
import com.devtools.service.timestamp.DateTimeResult;
import com.devtools.service.timestamp.DateTimeToTimestampRequest;
import com.devtools.service.timestamp.TimestampConversionException;
import com.devtools.service.timestamp.TimestampConversionService;
import com.devtools.service.timestamp.TimestampFormatPattern;
import com.devtools.service.timestamp.TimestampGranularity;
import com.devtools.service.timestamp.TimestampResult;
import com.devtools.service.timestamp.TimestampToDateTimeRequest;

class TimestampConversionServiceTest {

    private TimestampConversionService service;

    @BeforeEach
    void setUp() {
        service = new TimestampConversionService();
    }

    @Test
    void testEpochTimestampSecondsToUtcDateTime() {
        TimestampToDateTimeRequest request = new TimestampToDateTimeRequest(
                0L,
                TimestampGranularity.SECONDS,
                "UTC",
                TimestampFormatPattern.ISO_STANDARD
        );

        DateTimeResult result = service.convertTimestampToDateTime(request);

        assertEquals("1970-01-01 00:00:00", result.formattedDateTime());
        assertEquals("UTC", result.timezoneId());
        assertEquals(1970, result.year());
        assertEquals(1, result.month());
        assertEquals(1, result.day());
        assertEquals(0, result.hour());
        assertEquals(0, result.minute());
        assertEquals(0, result.second());
    }

    @Test
    void testEpochTimestampSecondsToBeijingDateTime() {
        TimestampToDateTimeRequest request = new TimestampToDateTimeRequest(
                0L,
                TimestampGranularity.SECONDS,
                "Asia/Shanghai",
                TimestampFormatPattern.ISO_STANDARD
        );

        DateTimeResult result = service.convertTimestampToDateTime(request);

        assertEquals("1970-01-01 08:00:00", result.formattedDateTime());
        assertEquals("Asia/Shanghai", result.timezoneId());
        assertEquals(1970, result.year());
        assertEquals(1, result.month());
        assertEquals(1, result.day());
        assertEquals(8, result.hour());
        assertEquals(0, result.minute());
        assertEquals(0, result.second());
    }

    @Test
    void testEpochTimestampMillisecondsToUtcDateTime() {
        TimestampToDateTimeRequest request = new TimestampToDateTimeRequest(
                0L,
                TimestampGranularity.MILLISECONDS,
                "UTC",
                TimestampFormatPattern.ISO_STANDARD
        );

        DateTimeResult result = service.convertTimestampToDateTime(request);

        assertEquals("1970-01-01 00:00:00", result.formattedDateTime());
        assertEquals("UTC", result.timezoneId());
    }

    @Test
    void testTimestampToDateTimeSlashFormat() {
        TimestampToDateTimeRequest request = new TimestampToDateTimeRequest(
                1609459200L,
                TimestampGranularity.SECONDS,
                "UTC",
                TimestampFormatPattern.SLASH_SEPARATOR
        );

        DateTimeResult result = service.convertTimestampToDateTime(request);

        assertEquals("2021/01/01 00:00:00", result.formattedDateTime());
        assertEquals("YYYY/mm/dd HH:mm:ss", result.formatPattern());
    }

    @Test
    void testDifferentTimezoneNewYork() {
        TimestampToDateTimeRequest request = new TimestampToDateTimeRequest(
                1609459200L,
                TimestampGranularity.SECONDS,
                "America/New_York",
                TimestampFormatPattern.ISO_STANDARD
        );

        DateTimeResult result = service.convertTimestampToDateTime(request);

        assertEquals("2020-12-31 19:00:00", result.formattedDateTime());
        assertEquals("America/New_York", result.timezoneId());
    }

    @Test
    void testDateTimeToTimestampUtcSeconds() {
        DateTimeToTimestampRequest request = new DateTimeToTimestampRequest(
                "2021-01-01 00:00:00",
                "UTC",
                TimestampFormatPattern.ISO_STANDARD,
                TimestampGranularity.SECONDS
        );

        TimestampResult result = service.convertDateTimeToTimestamp(request);

        assertEquals(1609459200L, result.timestamp());
        assertEquals(TimestampGranularity.SECONDS, result.granularity());
        assertEquals("UTC", result.timezoneId());
    }

    @Test
    void testDateTimeToTimestampBeijingSeconds() {
        DateTimeToTimestampRequest request = new DateTimeToTimestampRequest(
                "2021-01-01 08:00:00",
                "Asia/Shanghai",
                TimestampFormatPattern.ISO_STANDARD,
                TimestampGranularity.SECONDS
        );

        TimestampResult result = service.convertDateTimeToTimestamp(request);

        assertEquals(1609459200L, result.timestamp());
        assertEquals("Asia/Shanghai", result.timezoneId());
    }

    @Test
    void testDateTimeToTimestampMilliseconds() {
        DateTimeToTimestampRequest request = new DateTimeToTimestampRequest(
                "2021-01-01 00:00:00",
                "UTC",
                TimestampFormatPattern.ISO_STANDARD,
                TimestampGranularity.MILLISECONDS
        );

        TimestampResult result = service.convertDateTimeToTimestamp(request);

        assertEquals(1609459200000L, result.timestamp());
        assertEquals(TimestampGranularity.MILLISECONDS, result.granularity());
    }

    @Test
    void testDateTimeToTimestampSlashFormat() {
        DateTimeToTimestampRequest request = new DateTimeToTimestampRequest(
                "2021/01/01 00:00:00",
                "UTC",
                TimestampFormatPattern.SLASH_SEPARATOR,
                TimestampGranularity.SECONDS
        );

        TimestampResult result = service.convertDateTimeToTimestamp(request);

        assertEquals(1609459200L, result.timestamp());
        assertEquals("2021/01/01 00:00:00", result.originalDateTimeString());
    }

    @Test
    void testBatchTimestampToDateTimeAllSuccess() {
        BatchTimestampToDateTimeRequest request = new BatchTimestampToDateTimeRequest(
                List.of(
                        new TimestampToDateTimeRequest(0L, TimestampGranularity.SECONDS, "UTC", TimestampFormatPattern.ISO_STANDARD),
                        new TimestampToDateTimeRequest(1609459200L, TimestampGranularity.SECONDS, "UTC", TimestampFormatPattern.ISO_STANDARD)
                ),
                true
        );

        BatchResult<DateTimeResult> result = service.batchConvertTimestampToDateTime(request);

        assertTrue(result.success());
        assertEquals(2, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(0, result.failureCount());

        assertEquals("1970-01-01 00:00:00", result.items().get(0).result().formattedDateTime());
        assertEquals("2021-01-01 00:00:00", result.items().get(1).result().formattedDateTime());
    }

    @Test
    void testBatchDateTimeToTimestampAllSuccess() {
        BatchDateTimeToTimestampRequest request = new BatchDateTimeToTimestampRequest(
                List.of(
                        new DateTimeToTimestampRequest("2021-01-01 00:00:00", "UTC", TimestampFormatPattern.ISO_STANDARD, TimestampGranularity.SECONDS),
                        new DateTimeToTimestampRequest("1970-01-01 00:00:00", "UTC", TimestampFormatPattern.ISO_STANDARD, TimestampGranularity.SECONDS)
                ),
                true
        );

        BatchResult<TimestampResult> result = service.batchConvertDateTimeToTimestamp(request);

        assertTrue(result.success());
        assertEquals(2, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(0, result.failureCount());

        assertEquals(1609459200L, result.items().get(0).result().timestamp());
        assertEquals(0L, result.items().get(1).result().timestamp());
    }

    @Test
    void testBatchConversionPartialFailureNoFailFast() {
        BatchTimestampToDateTimeRequest request = new BatchTimestampToDateTimeRequest(
                List.of(
                        new TimestampToDateTimeRequest(0L, TimestampGranularity.SECONDS, "UTC", TimestampFormatPattern.ISO_STANDARD),
                        new TimestampToDateTimeRequest(0L, TimestampGranularity.SECONDS, "Invalid/Timezone", TimestampFormatPattern.ISO_STANDARD),
                        new TimestampToDateTimeRequest(1609459200L, TimestampGranularity.SECONDS, "UTC", TimestampFormatPattern.ISO_STANDARD)
                ),
                false
        );

        BatchResult<DateTimeResult> result = service.batchConvertTimestampToDateTime(request);

        assertFalse(result.success());
        assertEquals(3, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(1, result.failureCount());

        assertTrue(result.items().get(0).success());
        assertFalse(result.items().get(1).success());
        assertEquals("INVALID_TIMEZONE", result.items().get(1).errorCode());
        assertTrue(result.items().get(2).success());
    }

    @Test
    void testBatchConversionPartialFailureFailFast() {
        BatchTimestampToDateTimeRequest request = new BatchTimestampToDateTimeRequest(
                List.of(
                        new TimestampToDateTimeRequest(0L, TimestampGranularity.SECONDS, "UTC", TimestampFormatPattern.ISO_STANDARD),
                        new TimestampToDateTimeRequest(0L, TimestampGranularity.SECONDS, "Invalid/Timezone", TimestampFormatPattern.ISO_STANDARD),
                        new TimestampToDateTimeRequest(1609459200L, TimestampGranularity.SECONDS, "UTC", TimestampFormatPattern.ISO_STANDARD)
                ),
                true
        );

        BatchResult<DateTimeResult> result = service.batchConvertTimestampToDateTime(request);

        assertFalse(result.success());
        assertEquals(3, result.totalCount());
        assertEquals(1, result.successCount());
        assertEquals(1, result.failureCount());

        assertTrue(result.items().get(0).success());
        assertFalse(result.items().get(1).success());
        assertEquals(2, result.items().size());
    }

    @Test
    void testRoundTripConversion() {
        long originalTimestamp = 1609459200L;
        String timezone = "UTC";

        TimestampToDateTimeRequest toDateRequest = new TimestampToDateTimeRequest(
                originalTimestamp,
                TimestampGranularity.SECONDS,
                timezone,
                TimestampFormatPattern.ISO_STANDARD
        );

        DateTimeResult dateResult = service.convertTimestampToDateTime(toDateRequest);

        DateTimeToTimestampRequest toTimestampRequest = new DateTimeToTimestampRequest(
                dateResult.formattedDateTime(),
                timezone,
                TimestampFormatPattern.ISO_STANDARD,
                TimestampGranularity.SECONDS
        );

        TimestampResult timestampResult = service.convertDateTimeToTimestamp(toTimestampRequest);

        assertEquals(originalTimestamp, timestampResult.timestamp());
    }

    @Test
    void testInvalidTimezoneThrowsException() {
        TimestampToDateTimeRequest request = new TimestampToDateTimeRequest(
                0L,
                TimestampGranularity.SECONDS,
                "Invalid/Timezone",
                TimestampFormatPattern.ISO_STANDARD
        );

        TimestampConversionException exception = assertThrows(
                TimestampConversionException.class,
                () -> service.convertTimestampToDateTime(request)
        );

        assertEquals("INVALID_TIMEZONE", exception.getErrorCode());
        assertTrue(exception.getMessage().contains("Invalid"));
    }

    @Test
    void testUnparseableDateTimeStringThrowsException() {
        DateTimeToTimestampRequest request = new DateTimeToTimestampRequest(
                "not-a-valid-date",
                "UTC",
                TimestampFormatPattern.ISO_STANDARD,
                TimestampGranularity.SECONDS
        );

        TimestampConversionException exception = assertThrows(
                TimestampConversionException.class,
                () -> service.convertDateTimeToTimestamp(request)
        );

        assertEquals("PARSE_FAILED", exception.getErrorCode());
        assertTrue(exception.getMessage().contains("not-a-valid-date"));
    }

    @Test
    void testNullTimezoneThrowsException() {
        TimestampToDateTimeRequest request = new TimestampToDateTimeRequest(
                0L,
                TimestampGranularity.SECONDS,
                null,
                TimestampFormatPattern.ISO_STANDARD
        );

        TimestampConversionException exception = assertThrows(
                TimestampConversionException.class,
                () -> service.convertTimestampToDateTime(request)
        );

        assertEquals("INVALID_TIMEZONE", exception.getErrorCode());
        assertTrue(exception.getMessage().toLowerCase().contains("timezone"));
    }

    @Test
    void testBlankDateTimeStringThrowsException() {
        DateTimeToTimestampRequest request = new DateTimeToTimestampRequest(
                "   ",
                "UTC",
                TimestampFormatPattern.ISO_STANDARD,
                TimestampGranularity.SECONDS
        );

        TimestampConversionException exception = assertThrows(
                TimestampConversionException.class,
                () -> service.convertDateTimeToTimestamp(request)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
        assertTrue(exception.getMessage().toLowerCase().contains("date"));
    }

    @Test
    void testNullFormatPatternThrowsException() {
        TimestampToDateTimeRequest request = new TimestampToDateTimeRequest(
                0L,
                TimestampGranularity.SECONDS,
                "UTC",
                null
        );

        TimestampConversionException exception = assertThrows(
                TimestampConversionException.class,
                () -> service.convertTimestampToDateTime(request)
        );

        assertEquals("INVALID_FORMAT_PATTERN", exception.getErrorCode());
        assertTrue(exception.getMessage().toLowerCase().contains("pattern"));
    }

    @Test
    void testNullGranularityThrowsException() {
        TimestampToDateTimeRequest request = new TimestampToDateTimeRequest(
                0L,
                null,
                "UTC",
                TimestampFormatPattern.ISO_STANDARD
        );

        TimestampConversionException exception = assertThrows(
                TimestampConversionException.class,
                () -> service.convertTimestampToDateTime(request)
        );

        assertEquals("INVALID_FORMAT_PATTERN", exception.getErrorCode());
        assertTrue(exception.getMessage().toLowerCase().contains("granularity"));
    }

    @Test
    void testNullRequestThrowsException() {
        TimestampConversionException exception = assertThrows(
                TimestampConversionException.class,
                () -> service.convertTimestampToDateTime(null)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
        assertTrue(exception.getMessage().toLowerCase().contains("request"));
    }

    @Test
    void testTokyoTimezone() {
        TimestampToDateTimeRequest request = new TimestampToDateTimeRequest(
                0L,
                TimestampGranularity.SECONDS,
                "Asia/Tokyo",
                TimestampFormatPattern.ISO_STANDARD
        );

        DateTimeResult result = service.convertTimestampToDateTime(request);

        assertEquals("1970-01-01 09:00:00", result.formattedDateTime());
        assertEquals("Asia/Tokyo", result.timezoneId());
    }

    @Test
    void testLondonTimezoneWinter() {
        TimestampToDateTimeRequest request = new TimestampToDateTimeRequest(
                0L,
                TimestampGranularity.SECONDS,
                "Europe/London",
                TimestampFormatPattern.ISO_STANDARD
        );

        DateTimeResult result = service.convertTimestampToDateTime(request);

        assertEquals("1970-01-01 01:00:00", result.formattedDateTime());
        assertEquals("Europe/London", result.timezoneId());
    }

    @Test
    void testSameTimestampDifferentTimezones() {
        long timestamp = 1609459200L;

        DateTimeResult utcResult = service.convertTimestampToDateTime(
                new TimestampToDateTimeRequest(timestamp, TimestampGranularity.SECONDS, "UTC", TimestampFormatPattern.ISO_STANDARD)
        );

        DateTimeResult beijingResult = service.convertTimestampToDateTime(
                new TimestampToDateTimeRequest(timestamp, TimestampGranularity.SECONDS, "Asia/Shanghai", TimestampFormatPattern.ISO_STANDARD)
        );

        DateTimeResult newYorkResult = service.convertTimestampToDateTime(
                new TimestampToDateTimeRequest(timestamp, TimestampGranularity.SECONDS, "America/New_York", TimestampFormatPattern.ISO_STANDARD)
        );

        assertEquals("2021-01-01 00:00:00", utcResult.formattedDateTime());
        assertEquals("2021-01-01 08:00:00", beijingResult.formattedDateTime());
        assertEquals("2020-12-31 19:00:00", newYorkResult.formattedDateTime());
    }

    @Test
    void testSameTimestampDifferentFormatPatterns() {
        long timestamp = 1609459200L;
        String timezone = "UTC";

        DateTimeResult isoResult = service.convertTimestampToDateTime(
                new TimestampToDateTimeRequest(timestamp, TimestampGranularity.SECONDS, timezone, TimestampFormatPattern.ISO_STANDARD)
        );

        DateTimeResult slashResult = service.convertTimestampToDateTime(
                new TimestampToDateTimeRequest(timestamp, TimestampGranularity.SECONDS, timezone, TimestampFormatPattern.SLASH_SEPARATOR)
        );

        assertEquals("2021-01-01 00:00:00", isoResult.formattedDateTime());
        assertEquals("2021/01/01 00:00:00", slashResult.formattedDateTime());
    }

    @Test
    void testBatchConversionPreservesOrder() {
        List<TimestampToDateTimeRequest> requests = List.of(
                new TimestampToDateTimeRequest(0L, TimestampGranularity.SECONDS, "UTC", TimestampFormatPattern.ISO_STANDARD),
                new TimestampToDateTimeRequest(1609459200L, TimestampGranularity.SECONDS, "UTC", TimestampFormatPattern.ISO_STANDARD),
                new TimestampToDateTimeRequest(1609545600L, TimestampGranularity.SECONDS, "UTC", TimestampFormatPattern.ISO_STANDARD)
        );

        BatchTimestampToDateTimeRequest batchRequest = new BatchTimestampToDateTimeRequest(
                requests,
                true
        );

        BatchResult<DateTimeResult> result = service.batchConvertTimestampToDateTime(batchRequest);

        assertEquals(3, result.items().size());
        assertEquals(0, result.items().get(0).index());
        assertEquals(1, result.items().get(1).index());
        assertEquals(2, result.items().get(2).index());

        assertEquals("1970-01-01 00:00:00", result.items().get(0).result().formattedDateTime());
        assertEquals("2021-01-01 00:00:00", result.items().get(1).result().formattedDateTime());
        assertEquals("2021-01-02 00:00:00", result.items().get(2).result().formattedDateTime());
    }

    @Test
    void testBoundaryYear2099() {
        DateTimeToTimestampRequest request = new DateTimeToTimestampRequest(
                "2099-12-31 23:59:59",
                "UTC",
                TimestampFormatPattern.ISO_STANDARD,
                TimestampGranularity.SECONDS
        );

        TimestampResult result = service.convertDateTimeToTimestamp(request);

        assertNotNull(result);
        assertTrue(result.timestamp() > 0);

        DateTimeResult dateResult = service.convertTimestampToDateTime(
                new TimestampToDateTimeRequest(result.timestamp(), TimestampGranularity.SECONDS, "UTC", TimestampFormatPattern.ISO_STANDARD)
        );

        assertEquals("2099-12-31 23:59:59", dateResult.formattedDateTime());
        assertEquals(2099, dateResult.year());
        assertEquals(12, dateResult.month());
        assertEquals(31, dateResult.day());
        assertEquals(23, dateResult.hour());
        assertEquals(59, dateResult.minute());
        assertEquals(59, dateResult.second());
    }

    @Test
    void testLeapYearFebruary29() {
        DateTimeToTimestampRequest request = new DateTimeToTimestampRequest(
                "2020-02-29 12:00:00",
                "UTC",
                TimestampFormatPattern.ISO_STANDARD,
                TimestampGranularity.SECONDS
        );

        TimestampResult result = service.convertDateTimeToTimestamp(request);

        assertNotNull(result);

        DateTimeResult dateResult = service.convertTimestampToDateTime(
                new TimestampToDateTimeRequest(result.timestamp(), TimestampGranularity.SECONDS, "UTC", TimestampFormatPattern.ISO_STANDARD)
        );

        assertEquals("2020-02-29 12:00:00", dateResult.formattedDateTime());
        assertEquals(2020, dateResult.year());
        assertEquals(2, dateResult.month());
        assertEquals(29, dateResult.day());
    }

    @Test
    void testFormatEuropeanDDMMYYYYHyphen() {
        TimestampToDateTimeRequest request = new TimestampToDateTimeRequest(
                1609459200L,
                TimestampGranularity.SECONDS,
                "UTC",
                TimestampFormatPattern.DD_MM_YYYY_HYPHEN
        );

        DateTimeResult result = service.convertTimestampToDateTime(request);

        assertEquals("01-01-2021 00:00:00", result.formattedDateTime());
    }

    @Test
    void testFormatEuropeanDDMMYYYYSlash() {
        TimestampToDateTimeRequest request = new TimestampToDateTimeRequest(
                1609459200L,
                TimestampGranularity.SECONDS,
                "UTC",
                TimestampFormatPattern.DD_MM_YYYY_SLASH
        );

        DateTimeResult result = service.convertTimestampToDateTime(request);

        assertEquals("01/01/2021 00:00:00", result.formattedDateTime());
    }

    @Test
    void testFormatAmericanMMDDYYYYHyphen() {
        TimestampToDateTimeRequest request = new TimestampToDateTimeRequest(
                1609459200L,
                TimestampGranularity.SECONDS,
                "UTC",
                TimestampFormatPattern.MM_DD_YYYY_HYPHEN
        );

        DateTimeResult result = service.convertTimestampToDateTime(request);

        assertEquals("01-01-2021 00:00:00", result.formattedDateTime());
    }

    @Test
    void testFormatAmericanMMDDYYYYSlash() {
        TimestampToDateTimeRequest request = new TimestampToDateTimeRequest(
                1609459200L,
                TimestampGranularity.SECONDS,
                "UTC",
                TimestampFormatPattern.MM_DD_YYYY_SLASH
        );

        DateTimeResult result = service.convertTimestampToDateTime(request);

        assertEquals("01/01/2021 00:00:00", result.formattedDateTime());
    }

    @Test
    void testFormatDotSeparator() {
        TimestampToDateTimeRequest request = new TimestampToDateTimeRequest(
                1609459200L,
                TimestampGranularity.SECONDS,
                "UTC",
                TimestampFormatPattern.YYYY_MM_DD_DOT
        );

        DateTimeResult result = service.convertTimestampToDateTime(request);

        assertEquals("2021.01.01 00:00:00", result.formattedDateTime());
    }

    @Test
    void testFormatDateOnly() {
        TimestampToDateTimeRequest request = new TimestampToDateTimeRequest(
                1609459200L,
                TimestampGranularity.SECONDS,
                "UTC",
                TimestampFormatPattern.ISO_DATE_ONLY
        );

        DateTimeResult result = service.convertTimestampToDateTime(request);

        assertEquals("2021-01-01", result.formattedDateTime());
    }

    @Test
    void testFormatTimeOnly() {
        TimestampToDateTimeRequest request = new TimestampToDateTimeRequest(
                1609459200L,
                TimestampGranularity.SECONDS,
                "UTC",
                TimestampFormatPattern.ISO_TIME_ONLY
        );

        DateTimeResult result = service.convertTimestampToDateTime(request);

        assertEquals("00:00:00", result.formattedDateTime());
    }

    @Test
    void testFormatISO8601() {
        TimestampToDateTimeRequest request = new TimestampToDateTimeRequest(
                1609459200L,
                TimestampGranularity.SECONDS,
                "UTC",
                TimestampFormatPattern.ISO_DATETIME_ISO8601
        );

        DateTimeResult result = service.convertTimestampToDateTime(request);

        assertEquals("2021-01-01T00:00:00", result.formattedDateTime());
    }

    @Test
    void testFormatEuropeanStandard() {
        TimestampToDateTimeRequest request = new TimestampToDateTimeRequest(
                1609459200L,
                TimestampGranularity.SECONDS,
                "UTC",
                TimestampFormatPattern.EU_STANDARD
        );

        DateTimeResult result = service.convertTimestampToDateTime(request);

        assertEquals("01.01.2021 00:00:00", result.formattedDateTime());
    }

    @Test
    void testFormatChineseStandard() {
        TimestampToDateTimeRequest request = new TimestampToDateTimeRequest(
                1609459200L,
                TimestampGranularity.SECONDS,
                "Asia/Shanghai",
                TimestampFormatPattern.CN_STANDARD
        );

        DateTimeResult result = service.convertTimestampToDateTime(request);

        assertEquals("2021年01月01日 08:00:00", result.formattedDateTime());
    }

    @Test
    void testFormatJapaneseStandard() {
        TimestampToDateTimeRequest request = new TimestampToDateTimeRequest(
                1609459200L,
                TimestampGranularity.SECONDS,
                "Asia/Tokyo",
                TimestampFormatPattern.JP_STANDARD
        );

        DateTimeResult result = service.convertTimestampToDateTime(request);

        assertEquals("2021年01月01日 09時00分00秒", result.formattedDateTime());
    }

    @Test
    void testParseChineseStandardFormat() {
        DateTimeToTimestampRequest request = new DateTimeToTimestampRequest(
                "2021年01月01日 08:00:00",
                "Asia/Shanghai",
                TimestampFormatPattern.CN_STANDARD,
                TimestampGranularity.SECONDS
        );

        TimestampResult result = service.convertDateTimeToTimestamp(request);

        assertEquals(1609459200L, result.timestamp());
    }

    @Test
    void testParseJapaneseStandardFormat() {
        DateTimeToTimestampRequest request = new DateTimeToTimestampRequest(
                "2021年01月01日 09時00分00秒",
                "Asia/Tokyo",
                TimestampFormatPattern.JP_STANDARD,
                TimestampGranularity.SECONDS
        );

        TimestampResult result = service.convertDateTimeToTimestamp(request);

        assertEquals(1609459200L, result.timestamp());
    }

    @Test
    void testTimezoneBerlin() {
        TimestampToDateTimeRequest request = new TimestampToDateTimeRequest(
                1609459200L,
                TimestampGranularity.SECONDS,
                "Europe/Berlin",
                TimestampFormatPattern.ISO_STANDARD
        );

        DateTimeResult result = service.convertTimestampToDateTime(request);

        assertEquals("2021-01-01 01:00:00", result.formattedDateTime());
    }

    @Test
    void testTimezoneSydney() {
        TimestampToDateTimeRequest request = new TimestampToDateTimeRequest(
                1609459200L,
                TimestampGranularity.SECONDS,
                "Australia/Sydney",
                TimestampFormatPattern.ISO_STANDARD
        );

        DateTimeResult result = service.convertTimestampToDateTime(request);

        assertEquals("2021-01-01 11:00:00", result.formattedDateTime());
    }

    @Test
    void testTimezoneMoscow() {
        TimestampToDateTimeRequest request = new TimestampToDateTimeRequest(
                1609459200L,
                TimestampGranularity.SECONDS,
                "Europe/Moscow",
                TimestampFormatPattern.ISO_STANDARD
        );

        DateTimeResult result = service.convertTimestampToDateTime(request);

        assertEquals("2021-01-01 03:00:00", result.formattedDateTime());
    }

    @Test
    void testTimezoneDubai() {
        TimestampToDateTimeRequest request = new TimestampToDateTimeRequest(
                1609459200L,
                TimestampGranularity.SECONDS,
                "Asia/Dubai",
                TimestampFormatPattern.ISO_STANDARD
        );

        DateTimeResult result = service.convertTimestampToDateTime(request);

        assertEquals("2021-01-01 04:00:00", result.formattedDateTime());
    }

    @Test
    void testTimezoneSingapore() {
        TimestampToDateTimeRequest request = new TimestampToDateTimeRequest(
                1609459200L,
                TimestampGranularity.SECONDS,
                "Asia/Singapore",
                TimestampFormatPattern.ISO_STANDARD
        );

        DateTimeResult result = service.convertTimestampToDateTime(request);

        assertEquals("2021-01-01 08:00:00", result.formattedDateTime());
    }

    @Test
    void testParseEuropeanFormat() {
        DateTimeToTimestampRequest request = new DateTimeToTimestampRequest(
                "01.01.2021 00:00:00",
                "UTC",
                TimestampFormatPattern.EU_STANDARD,
                TimestampGranularity.SECONDS
        );

        TimestampResult result = service.convertDateTimeToTimestamp(request);

        assertEquals(1609459200L, result.timestamp());
    }

    @Test
    void testParseDDMMYYYYFormat() {
        DateTimeToTimestampRequest request = new DateTimeToTimestampRequest(
                "01/01/2021 00:00:00",
                "UTC",
                TimestampFormatPattern.DD_MM_YYYY_SLASH,
                TimestampGranularity.SECONDS
        );

        TimestampResult result = service.convertDateTimeToTimestamp(request);

        assertEquals(1609459200L, result.timestamp());
    }

    @Test
    void testParseISO8601Format() {
        DateTimeToTimestampRequest request = new DateTimeToTimestampRequest(
                "2021-01-01T00:00:00",
                "UTC",
                TimestampFormatPattern.ISO_DATETIME_ISO8601,
                TimestampGranularity.SECONDS
        );

        TimestampResult result = service.convertDateTimeToTimestamp(request);

        assertEquals(1609459200L, result.timestamp());
    }

    @Test
    void testMultipleTimezonesSameTimestamp() {
        long timestamp = 1609459200L;

        DateTimeResult utc = service.convertTimestampToDateTime(
                new TimestampToDateTimeRequest(timestamp, TimestampGranularity.SECONDS, "UTC", TimestampFormatPattern.ISO_STANDARD));
        DateTimeResult berlin = service.convertTimestampToDateTime(
                new TimestampToDateTimeRequest(timestamp, TimestampGranularity.SECONDS, "Europe/Berlin", TimestampFormatPattern.ISO_STANDARD));
        DateTimeResult moscow = service.convertTimestampToDateTime(
                new TimestampToDateTimeRequest(timestamp, TimestampGranularity.SECONDS, "Europe/Moscow", TimestampFormatPattern.ISO_STANDARD));
        DateTimeResult dubai = service.convertTimestampToDateTime(
                new TimestampToDateTimeRequest(timestamp, TimestampGranularity.SECONDS, "Asia/Dubai", TimestampFormatPattern.ISO_STANDARD));
        DateTimeResult singapore = service.convertTimestampToDateTime(
                new TimestampToDateTimeRequest(timestamp, TimestampGranularity.SECONDS, "Asia/Singapore", TimestampFormatPattern.ISO_STANDARD));
        DateTimeResult sydney = service.convertTimestampToDateTime(
                new TimestampToDateTimeRequest(timestamp, TimestampGranularity.SECONDS, "Australia/Sydney", TimestampFormatPattern.ISO_STANDARD));

        assertEquals("2021-01-01 00:00:00", utc.formattedDateTime());
        assertEquals("2021-01-01 01:00:00", berlin.formattedDateTime());
        assertEquals("2021-01-01 03:00:00", moscow.formattedDateTime());
        assertEquals("2021-01-01 04:00:00", dubai.formattedDateTime());
        assertEquals("2021-01-01 08:00:00", singapore.formattedDateTime());
        assertEquals("2021-01-01 11:00:00", sydney.formattedDateTime());
    }

    @Test
    void testMultipleFormatsSameTimestamp() {
        long timestamp = 1609459200L;
        String timezone = "UTC";

        DateTimeResult iso = service.convertTimestampToDateTime(
                new TimestampToDateTimeRequest(timestamp, TimestampGranularity.SECONDS, timezone, TimestampFormatPattern.ISO_STANDARD));
        DateTimeResult slash = service.convertTimestampToDateTime(
                new TimestampToDateTimeRequest(timestamp, TimestampGranularity.SECONDS, timezone, TimestampFormatPattern.SLASH_SEPARATOR));
        DateTimeResult dot = service.convertTimestampToDateTime(
                new TimestampToDateTimeRequest(timestamp, TimestampGranularity.SECONDS, timezone, TimestampFormatPattern.YYYY_MM_DD_DOT));
        DateTimeResult eu = service.convertTimestampToDateTime(
                new TimestampToDateTimeRequest(timestamp, TimestampGranularity.SECONDS, timezone, TimestampFormatPattern.EU_STANDARD));
        DateTimeResult ddmmyyyy = service.convertTimestampToDateTime(
                new TimestampToDateTimeRequest(timestamp, TimestampGranularity.SECONDS, timezone, TimestampFormatPattern.DD_MM_YYYY_SLASH));
        DateTimeResult iso8601 = service.convertTimestampToDateTime(
                new TimestampToDateTimeRequest(timestamp, TimestampGranularity.SECONDS, timezone, TimestampFormatPattern.ISO_DATETIME_ISO8601));

        assertEquals("2021-01-01 00:00:00", iso.formattedDateTime());
        assertEquals("2021/01/01 00:00:00", slash.formattedDateTime());
        assertEquals("2021.01.01 00:00:00", dot.formattedDateTime());
        assertEquals("01.01.2021 00:00:00", eu.formattedDateTime());
        assertEquals("01/01/2021 00:00:00", ddmmyyyy.formattedDateTime());
        assertEquals("2021-01-01T00:00:00", iso8601.formattedDateTime());
    }
}
