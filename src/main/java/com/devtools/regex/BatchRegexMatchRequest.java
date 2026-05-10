package com.devtools.regex;

import java.util.List;

public record BatchRegexMatchRequest(
    List<RegexMatchRequest> items,
    boolean failFast
) {

    public static BatchRegexMatchRequest of(List<RegexMatchRequest> items, boolean failFast) {
        return new BatchRegexMatchRequest(items, failFast);
    }
}
