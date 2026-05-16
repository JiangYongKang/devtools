package com.devtools.tzschedbound;

import java.time.Instant;

public record TzSchedBoundRequest(
        String timeZone,
        BoundaryType boundaryType,
        IntervalMode intervalMode,
        Instant referenceUtc,
        FiscalWeekStart fiscalWeekStart,
        FiscalWeekYearRule fiscalWeekYearRule,
        Integer span
) {
}
