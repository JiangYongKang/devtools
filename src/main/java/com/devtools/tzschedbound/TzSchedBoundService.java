package com.devtools.tzschedbound;

import org.springframework.stereotype.Service;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;

@Service
public class TzSchedBoundService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_INVALID_TIMEZONE = "INVALID_TIMEZONE";
    private static final String ERROR_CODE_INVALID_BOUNDARY = "INVALID_BOUNDARY_TYPE";
    private static final String ERROR_CODE_INVALID_SPAN = "INVALID_SPAN";
    private static final String ERROR_CODE_SPAN_EXCEEDED = "SPAN_EXCEEDED";
    private static final String ERROR_CODE_BATCH_SIZE_EXCEEDED = "BATCH_SIZE_EXCEEDED";
    private static final String ERROR_CODE_FISCAL_WEEK_PARAMS = "INVALID_FISCAL_WEEK_PARAMS";

    private static final int MAX_SPAN = 366;
    private static final int MAX_BATCH_SIZE = 100;
    private static final int DST_NEAR_THRESHOLD_HOURS = 24;

    public TzSchedBoundResult calculateBoundary(TzSchedBoundRequest request) {
        validateRequest(request);

        ZoneId zoneId = ZoneId.of(request.timeZone());
        Instant referenceUtc = request.referenceUtc() != null ? request.referenceUtc() : Instant.now();
        IntervalMode intervalMode = request.intervalMode() != null ? request.intervalMode() : IntervalMode.HALF_OPEN;
        int span = request.span() != null ? request.span() : 1;

        ZonedDateTime zonedReference = referenceUtc.atZone(zoneId);

        BoundaryResult boundaries = calculateBoundaries(
                zonedReference,
                request.boundaryType(),
                intervalMode,
                span,
                request.fiscalWeekStart(),
                request.fiscalWeekYearRule()
        );

        boolean dstNearStart = isDstTransitionNear(boundaries.start(), zoneId);
        boolean dstNearEnd = isDstTransitionNear(boundaries.end(), zoneId);
        boolean normalizedShift = boundaries.normalizedShift();

        String localStart = boundaries.start().toLocalDateTime().toString();
        String localEnd = boundaries.end().toLocalDateTime().toString();

        String ambiguityNote = buildAmbiguityNote(dstNearStart, dstNearEnd, normalizedShift, boundaries);

        return new TzSchedBoundResult(
                request.timeZone(),
                request.boundaryType(),
                intervalMode,
                referenceUtc,
                boundaries.start().toInstant(),
                boundaries.end().toInstant(),
                localStart,
                localEnd,
                dstNearStart,
                dstNearEnd,
                normalizedShift,
                ambiguityNote
        );
    }

    public TzSchedBoundBatchResult calculateBatch(TzSchedBoundBatchRequest request) {
        if (request == null || request.items() == null) {
            throw new TzSchedBoundException(ERROR_CODE_NULL_INPUT, "Batch request cannot be null");
        }

        if (request.items().size() > MAX_BATCH_SIZE) {
            throw new TzSchedBoundException(ERROR_CODE_BATCH_SIZE_EXCEEDED,
                    "Batch size exceeds maximum of " + MAX_BATCH_SIZE);
        }

        List<TzSchedBoundBatchResult.BatchResultItem> items = new ArrayList<>();
        int successCount = 0;
        int failureCount = 0;
        boolean failFast = request.isFailFast();
        boolean truncated = false;

        for (int i = 0; i < request.items().size(); i++) {
            TzSchedBoundRequest itemRequest = request.items().get(i);
            try {
                TzSchedBoundResult result = calculateBoundary(itemRequest);
                items.add(new TzSchedBoundBatchResult.BatchResultItem(i, true, result, null, null));
                successCount++;
            } catch (TzSchedBoundException e) {
                items.add(new TzSchedBoundBatchResult.BatchResultItem(i, false, null, e.getErrorCode(), e.getMessage()));
                failureCount++;
                if (failFast) {
                    truncated = true;
                    break;
                }
            }
        }

        return new TzSchedBoundBatchResult(
                failureCount == 0 && !truncated,
                request.items().size(),
                successCount,
                failureCount,
                truncated,
                items
        );
    }

    private void validateRequest(TzSchedBoundRequest request) {
        if (request == null) {
            throw new TzSchedBoundException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.timeZone() == null || request.timeZone().isBlank()) {
            throw new TzSchedBoundException(ERROR_CODE_NULL_INPUT, "Timezone cannot be null or blank");
        }
        try {
            ZoneId.of(request.timeZone());
        } catch (DateTimeException e) {
            throw new TzSchedBoundException(ERROR_CODE_INVALID_TIMEZONE,
                    "Invalid timezone identifier: " + request.timeZone());
        }
        if (request.boundaryType() == null) {
            throw new TzSchedBoundException(ERROR_CODE_NULL_INPUT, "Boundary type cannot be null");
        }
        if (request.span() != null && request.span() < 1) {
            throw new TzSchedBoundException(ERROR_CODE_INVALID_SPAN, "Span must be at least 1");
        }
        if (request.span() != null && request.span() > MAX_SPAN) {
            throw new TzSchedBoundException(ERROR_CODE_SPAN_EXCEEDED,
                    "Span exceeds maximum of " + MAX_SPAN);
        }
        if (request.boundaryType() == BoundaryType.FISCAL_WEEK) {
            if (request.fiscalWeekStart() == null) {
                throw new TzSchedBoundException(ERROR_CODE_FISCAL_WEEK_PARAMS,
                        "fiscalWeekStart is required for FISCAL_WEEK boundary type");
            }
        }
    }

    private BoundaryResult calculateBoundaries(
            ZonedDateTime reference,
            BoundaryType boundaryType,
            IntervalMode intervalMode,
            int span,
            FiscalWeekStart fiscalWeekStart,
            FiscalWeekYearRule fiscalWeekYearRule
    ) {
        return switch (boundaryType) {
            case NATURAL_DAY -> calculateNaturalDayBoundary(reference, intervalMode, span);
            case NATURAL_WEEK -> calculateNaturalWeekBoundary(reference, intervalMode, span);
            case NATURAL_MONTH -> calculateNaturalMonthBoundary(reference, intervalMode, span);
            case FISCAL_WEEK -> calculateFiscalWeekBoundary(reference, intervalMode, span, fiscalWeekStart, fiscalWeekYearRule);
        };
    }

    private BoundaryResult calculateNaturalDayBoundary(ZonedDateTime reference, IntervalMode intervalMode, int span) {
        ZonedDateTime startOfDay = reference.truncatedTo(ChronoUnit.DAYS);
        ZonedDateTime end = startOfDay.plusDays(span);

        if (intervalMode == IntervalMode.CLOSED) {
            end = end.minusNanos(1);
        }

        boolean normalized = !startOfDay.truncatedTo(ChronoUnit.HOURS).equals(startOfDay);

        return new BoundaryResult(startOfDay, end, normalized);
    }

    private BoundaryResult calculateNaturalWeekBoundary(ZonedDateTime reference, IntervalMode intervalMode, int span) {
        ZonedDateTime startOfWeek = reference.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                .truncatedTo(ChronoUnit.DAYS);
        ZonedDateTime end = startOfWeek.plusWeeks(span);

        if (intervalMode == IntervalMode.CLOSED) {
            end = end.minusNanos(1);
        }

        boolean normalized = !startOfWeek.truncatedTo(ChronoUnit.HOURS).equals(startOfWeek);

        return new BoundaryResult(startOfWeek, end, normalized);
    }

    private BoundaryResult calculateNaturalMonthBoundary(ZonedDateTime reference, IntervalMode intervalMode, int span) {
        ZonedDateTime startOfMonth = reference.with(TemporalAdjusters.firstDayOfMonth())
                .truncatedTo(ChronoUnit.DAYS);
        ZonedDateTime end = startOfMonth.plusMonths(span);

        if (intervalMode == IntervalMode.CLOSED) {
            end = end.minusNanos(1);
        }

        boolean normalized = !startOfMonth.truncatedTo(ChronoUnit.HOURS).equals(startOfMonth);

        return new BoundaryResult(startOfMonth, end, normalized);
    }

    private BoundaryResult calculateFiscalWeekBoundary(
            ZonedDateTime reference,
            IntervalMode intervalMode,
            int span,
            FiscalWeekStart fiscalWeekStart,
            FiscalWeekYearRule fiscalWeekYearRule
    ) {
        DayOfWeek startDayOfWeek = mapToDayOfWeek(fiscalWeekStart);

        ZonedDateTime startOfWeek = reference.with(TemporalAdjusters.previousOrSame(startDayOfWeek))
                .truncatedTo(ChronoUnit.DAYS);

        ZonedDateTime end = startOfWeek.plusWeeks(span);

        if (intervalMode == IntervalMode.CLOSED) {
            end = end.minusNanos(1);
        }

        boolean normalized = !startOfWeek.truncatedTo(ChronoUnit.HOURS).equals(startOfWeek);

        return new BoundaryResult(startOfWeek, end, normalized);
    }

    private DayOfWeek mapToDayOfWeek(FiscalWeekStart fiscalWeekStart) {
        return switch (fiscalWeekStart) {
            case MONDAY -> DayOfWeek.MONDAY;
            case TUESDAY -> DayOfWeek.TUESDAY;
            case WEDNESDAY -> DayOfWeek.WEDNESDAY;
            case THURSDAY -> DayOfWeek.THURSDAY;
            case FRIDAY -> DayOfWeek.FRIDAY;
            case SATURDAY -> DayOfWeek.SATURDAY;
            case SUNDAY -> DayOfWeek.SUNDAY;
        };
    }

    private boolean isDstTransitionNear(ZonedDateTime dateTime, ZoneId zoneId) {
        Instant instant = dateTime.toInstant();
        Instant before = instant.minus(DST_NEAR_THRESHOLD_HOURS, ChronoUnit.HOURS);
        Instant after = instant.plus(DST_NEAR_THRESHOLD_HOURS, ChronoUnit.HOURS);

        ZonedDateTime zonedBefore = before.atZone(zoneId);
        ZonedDateTime zonedAfter = after.atZone(zoneId);

        ZoneOffset offsetBefore = zonedBefore.getOffset();
        ZoneOffset offsetAfter = zonedAfter.getOffset();

        return !offsetBefore.equals(offsetAfter);
    }

    private String buildAmbiguityNote(boolean dstNearStart, boolean dstNearEnd, boolean normalizedShift, BoundaryResult boundaries) {
        StringBuilder note = new StringBuilder();
        if (dstNearStart) {
            note.append("Start boundary is near DST transition. ");
        }
        if (dstNearEnd) {
            note.append("End boundary is near DST transition. ");
        }
        if (normalizedShift) {
            note.append("Boundary was normalized due to non-existent local time.");
        }
        return note.length() > 0 ? note.toString().trim() : null;
    }

    private record BoundaryResult(ZonedDateTime start, ZonedDateTime end, boolean normalizedShift) {
    }
}
