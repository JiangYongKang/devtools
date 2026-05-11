package com.devtools.unicodequery;

public record UnicodeQueryRequest(
        QueryType queryType,
        String input,
        Integer codepoint,
        Integer highSurrogate,
        Integer lowSurrogate,
        String nameFragment,
        Boolean caseSensitive,
        Integer maxResults
) {

    public enum QueryType {
        CODEPOINT,
        SURROGATE_PAIR,
        CHARACTER,
        NAME_SEARCH,
        STRING_DECOMPOSE
    }

    public UnicodeQueryRequest {
        if (caseSensitive == null) {
            caseSensitive = false;
        }
        if (maxResults == null) {
            maxResults = 50;
        }
    }

    public boolean caseSensitiveOrDefault() {
        return caseSensitive != null && caseSensitive;
    }

    public int maxResultsOrDefault() {
        return maxResults != null ? maxResults : 50;
    }
}
