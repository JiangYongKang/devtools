package com.devtools.tzschedbound;

import java.time.Instant;

public record TzSchedBoundApiRequest(
        String timeZone,
        BoundaryType boundaryType,
        IntervalMode intervalMode,
        Instant referenceUtc,
        FiscalWeekStart fiscalWeekStart,
        FiscalWeekYearRule fiscalWeekYearRule,
        Integer span
) {

    public TzSchedBoundRequest toServiceRequest() {
        return new TzSchedBoundRequest(
                timeZone,
                boundaryType,
                intervalMode,
                referenceUtc,
                fiscalWeekStart,
                fiscalWeekYearRule,
                span
        );
    }
}
