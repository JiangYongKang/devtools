package com.devtools.sensword;

public record SensWordHit(
        int startIndex,
        int endIndex,
        String matchedText,
        String wordCanonical
) {
}
