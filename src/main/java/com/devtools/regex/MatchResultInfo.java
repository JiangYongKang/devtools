package com.devtools.regex;

import java.util.List;
import java.util.Map;

public record MatchResultInfo(
    int index,
    int start,
    int end,
    String value,
    List<CaptureGroupInfo> captureGroups,
    Map<String, CaptureGroupInfo> namedGroups,
    LineColInfo startLineCol,
    LineColInfo endLineCol
) {
}
