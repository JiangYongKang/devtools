package com.devtools.unicodequery;

import java.util.List;

public record UnicodeQueryResult(
        int codepoint,
        String hexCodepoint,
        String character,
        String utf16Representation,
        String name,
        String category,
        String categoryCode,
        Integer numericValue,
        String block,
        String script,
        Boolean isSurrogate,
        Boolean isHighSurrogate,
        Boolean isLowSurrogate,
        Integer highSurrogate,
        Integer lowSurrogate,
        String decomposition,
        List<UnicodeQueryResult> decomposedCharacters
) {

    public static UnicodeQueryResult fromCodepointInfo(
            int codepoint,
            String hexCodepoint,
            String character,
            String utf16Representation,
            String name,
            String category,
            String categoryCode,
            Integer numericValue,
            String block,
            String script,
            Boolean isSurrogate,
            Boolean isHighSurrogate,
            Boolean isLowSurrogate,
            Integer highSurrogate,
            Integer lowSurrogate
    ) {
        return new UnicodeQueryResult(
                codepoint, hexCodepoint, character, utf16Representation,
                name, category, categoryCode, numericValue, block, script,
                isSurrogate, isHighSurrogate, isLowSurrogate,
                highSurrogate, lowSurrogate, null, null
        );
    }

    public static UnicodeQueryResult fromSearchMatch(
            int codepoint,
            String hexCodepoint,
            String character,
            String name
    ) {
        return new UnicodeQueryResult(
                codepoint, hexCodepoint, character, null,
                name, null, null, null, null, null,
                null, null, null, null, null, null, null
        );
    }
}
