package com.devtools.regex;

import java.util.Collections;
import java.util.List;

public record RegexMatchResult(
    boolean matched,
    int totalMatches,
    String pattern,
    int flags,
    List<MatchResultInfo> matches,
    List<HighlightSpan> highlightSpans
) {

    public static RegexMatchResult empty(String pattern, int flags) {
        return new RegexMatchResult(false, 0, pattern, flags, Collections.emptyList(), Collections.emptyList());
    }
}
