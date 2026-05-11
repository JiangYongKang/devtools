package com.devtools.unicodequery;

public record UnicodeApiRequest(
        String queryType,
        String input,
        Integer codepoint,
        Integer highSurrogate,
        Integer lowSurrogate,
        String nameFragment,
        Boolean caseSensitive,
        Integer maxResults
) {
}
