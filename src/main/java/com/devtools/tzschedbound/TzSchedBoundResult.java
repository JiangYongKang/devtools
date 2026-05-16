package com.devtools.tzschedbound;

import java.time.Instant;
import java.time.ZoneId;

public record TzSchedBoundResult(
        String timeZone,
        BoundaryType boundaryType,
        IntervalMode intervalMode,
        Instant referenceUtc,
        Instant startInstant,
        Instant endInstant,
        String localStart,
        String localEnd,
        boolean dstTransitionNearStart,
        boolean dstTransitionNearEnd,
        boolean normalizedShift,
        String ambiguityNote
) {
}
