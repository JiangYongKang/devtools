package com.devtools.textdiff;

import java.util.List;

public record TextDiffApiResult(
    boolean hasDifferences,
    int totalSegments,
    int deleteCount,
    int insertCount,
    List<DiffSegment> segments
) {
}
