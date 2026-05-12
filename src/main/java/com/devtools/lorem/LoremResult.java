package com.devtools.lorem;

public record LoremResult(
        String text,
        int totalParagraphs,
        int totalChars,
        int charsCounted,
        LoremLanguage language,
        LoremCountMode countMode
) {
}
