package com.devtools.controller.timestamp;

import com.devtools.service.timestamp.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/api/timestamp")
public class TimestampController {

    private final TimestampConversionService conversionService;

    @Autowired
    public TimestampController(TimestampConversionService conversionService) {
        this.conversionService = conversionService;
    }

    @PostMapping("/toDateTime")
    public ResponseEntity<ApiResponse<DateTimeResult>> convertTimestampToDateTime(
            @RequestBody TimestampApiRequest request
    ) {
        try {
            TimestampGranularity granularity = parseGranularity(request.granularity());
            String timezoneId = request.timezoneId();
            TimestampFormatPattern formatPattern = parseFormatPattern(request.formatPattern());
            Long timestamp = request.timestamp();

            if (timestamp == null) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("NULL_INPUT", "timestamp is required"));
            }

            TimestampToDateTimeRequest serviceRequest = new TimestampToDateTimeRequest(
                    timestamp,
                    granularity,
                    timezoneId,
                    formatPattern
            );

            DateTimeResult result = conversionService.convertTimestampToDateTime(serviceRequest);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (TimestampConversionException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/toTimestamp")
    public ResponseEntity<ApiResponse<TimestampResult>> convertDateTimeToTimestamp(
            @RequestBody TimestampApiRequest request
    ) {
        try {
            String dateTimeString = request.dateTimeString();
            String timezoneId = request.timezoneId();
            TimestampFormatPattern formatPattern = parseFormatPattern(request.formatPattern());
            TimestampGranularity granularity = parseGranularity(request.granularity());

            if (dateTimeString == null || dateTimeString.isBlank()) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("NULL_INPUT", "dateTimeString is required"));
            }

            DateTimeToTimestampRequest serviceRequest = new DateTimeToTimestampRequest(
                    dateTimeString,
                    timezoneId,
                    formatPattern,
                    granularity
            );

            TimestampResult result = conversionService.convertDateTimeToTimestamp(serviceRequest);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (TimestampConversionException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/batch/toDateTime")
    public ResponseEntity<ApiResponse<BatchResult<DateTimeResult>>> batchConvertTimestampToDateTime(
            @RequestBody List<TimestampApiRequest> requests
    ) {
        try {
            if (requests == null || requests.isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("NULL_INPUT", "requests list cannot be empty"));
            }

            List<TimestampToDateTimeRequest> serviceRequests = requests.stream()
                    .map(req -> {
                        TimestampGranularity granularity = parseGranularity(req.granularity());
                        TimestampFormatPattern formatPattern = parseFormatPattern(req.formatPattern());
                        Long timestamp = req.timestamp();
                        if (timestamp == null) {
                            throw new IllegalArgumentException("timestamp is required");
                        }
                        return new TimestampToDateTimeRequest(
                                timestamp,
                                granularity,
                                req.timezoneId(),
                                formatPattern
                        );
                    })
                    .toList();

            boolean failFast = requests.stream()
                    .map(TimestampApiRequest::failFast)
                    .findFirst()
                    .orElse(false);

            BatchTimestampToDateTimeRequest batchRequest = new BatchTimestampToDateTimeRequest(
                    serviceRequests,
                    failFast
            );

            BatchResult<DateTimeResult> result = conversionService.batchConvertTimestampToDateTime(batchRequest);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (TimestampConversionException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/batch/toTimestamp")
    public ResponseEntity<ApiResponse<BatchResult<TimestampResult>>> batchConvertDateTimeToTimestamp(
            @RequestBody List<TimestampApiRequest> requests
    ) {
        try {
            if (requests == null || requests.isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("NULL_INPUT", "requests list cannot be empty"));
            }

            List<DateTimeToTimestampRequest> serviceRequests = requests.stream()
                    .map(req -> {
                        TimestampGranularity granularity = parseGranularity(req.granularity());
                        TimestampFormatPattern formatPattern = parseFormatPattern(req.formatPattern());
                        String dateTimeString = req.dateTimeString();
                        if (dateTimeString == null || dateTimeString.isBlank()) {
                            throw new IllegalArgumentException("dateTimeString is required");
                        }
                        return new DateTimeToTimestampRequest(
                                dateTimeString,
                                req.timezoneId(),
                                formatPattern,
                                granularity
                        );
                    })
                    .toList();

            boolean failFast = requests.stream()
                    .map(TimestampApiRequest::failFast)
                    .findFirst()
                    .orElse(false);

            BatchDateTimeToTimestampRequest batchRequest = new BatchDateTimeToTimestampRequest(
                    serviceRequests,
                    failFast
            );

            BatchResult<TimestampResult> result = conversionService.batchConvertDateTimeToTimestamp(batchRequest);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (TimestampConversionException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    private TimestampGranularity parseGranularity(String granularity) {
        if (granularity == null || granularity.isBlank()) {
            return TimestampGranularity.SECONDS;
        }
        try {
            return TimestampGranularity.valueOf(granularity.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid granularity: " + granularity + ". Must be 'SECONDS' or 'MILLISECONDS'");
        }
    }

    private TimestampFormatPattern parseFormatPattern(String formatPattern) {
        if (formatPattern == null || formatPattern.isBlank()) {
            return TimestampFormatPattern.ISO_STANDARD;
        }

        Optional<TimestampFormatPattern> byName = TimestampFormatPattern.fromName(formatPattern);
        if (byName.isPresent()) {
            return byName.get();
        }

        Optional<TimestampFormatPattern> byDisplay = TimestampFormatPattern.fromDisplayPattern(formatPattern);
        if (byDisplay.isPresent()) {
            return byDisplay.get();
        }

        String upper = formatPattern.toUpperCase();
        return switch (upper) {
            case "YYYY-MM-DD HH:MM:SS", "ISO_STANDARD" -> TimestampFormatPattern.ISO_STANDARD;
            case "YYYY/MM/DD HH:MM:SS", "SLASH_SEPARATOR" -> TimestampFormatPattern.SLASH_SEPARATOR;
            case "DD-MM-YYYY HH:MM:SS", "DD_MM_YYYY_HYPHEN" -> TimestampFormatPattern.DD_MM_YYYY_HYPHEN;
            case "DD/MM/YYYY HH:MM:SS", "DD_MM_YYYY_SLASH" -> TimestampFormatPattern.DD_MM_YYYY_SLASH;
            case "MM-DD-YYYY HH:MM:SS", "MM_DD_YYYY_HYPHEN" -> TimestampFormatPattern.MM_DD_YYYY_HYPHEN;
            case "MM/DD/YYYY HH:MM:SS", "MM_DD_YYYY_SLASH" -> TimestampFormatPattern.MM_DD_YYYY_SLASH;
            case "YYYY.MM.DD HH:MM:SS", "YYYY_MM_DD_DOT" -> TimestampFormatPattern.YYYY_MM_DD_DOT;
            case "YYYY-MM-DD", "ISO_DATE_ONLY" -> TimestampFormatPattern.ISO_DATE_ONLY;
            case "HH:MM:SS", "ISO_TIME_ONLY" -> TimestampFormatPattern.ISO_TIME_ONLY;
            case "YYYY-MM-DDTHH:MM:SS", "ISO_DATETIME_ISO8601" -> TimestampFormatPattern.ISO_DATETIME_ISO8601;
            case "US_STANDARD", "AMERICAN" -> TimestampFormatPattern.US_STANDARD;
            case "EU_STANDARD", "EUROPEAN" -> TimestampFormatPattern.EU_STANDARD;
            case "CN_STANDARD", "CHINESE" -> TimestampFormatPattern.CN_STANDARD;
            case "JP_STANDARD", "JAPANESE" -> TimestampFormatPattern.JP_STANDARD;
            default -> throw new IllegalArgumentException(
                    "Invalid formatPattern: " + formatPattern + ". Supported formats: " +
                    "ISO_STANDARD, SLASH_SEPARATOR, DD_MM_YYYY_HYPHEN, DD_MM_YYYY_SLASH, " +
                    "MM_DD_YYYY_HYPHEN, MM_DD_YYYY_SLASH, YYYY_MM_DD_DOT, ISO_DATE_ONLY, " +
                    "ISO_TIME_ONLY, ISO_DATETIME_ISO8601, US_STANDARD, EU_STANDARD, CN_STANDARD, JP_STANDARD"
            );
        };
    }
}
