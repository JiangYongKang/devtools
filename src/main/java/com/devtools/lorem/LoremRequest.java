package com.devtools.lorem;

public record LoremRequest(
        Integer paragraphCount,
        Integer totalChars,
        Integer charsPerParagraph,
        Integer vocabSize,
        Long seed,
        LoremLanguage language,
        LoremCountMode countMode,
        Boolean includeTitle,
        String separator,
        Integer maxTotalChars
) {

    public static final int DEFAULT_PARAGRAPH_COUNT = 3;
    public static final int DEFAULT_CHARS_PER_PARAGRAPH = 200;
    public static final int DEFAULT_MAX_TOTAL_CHARS = 50000;
    public static final String DEFAULT_SEPARATOR = "\n\n";

    public Integer paragraphCountOrDefault() {
        return paragraphCount != null ? paragraphCount : DEFAULT_PARAGRAPH_COUNT;
    }

    public Integer charsPerParagraphOrDefault() {
        return charsPerParagraph != null ? charsPerParagraph : DEFAULT_CHARS_PER_PARAGRAPH;
    }

    public LoremLanguage languageOrDefault() {
        return language != null ? language : LoremLanguage.defaultLanguage();
    }

    public LoremCountMode countModeOrDefault() {
        return countMode != null ? countMode : LoremCountMode.defaultMode();
    }

    public Boolean includeTitleOrDefault() {
        return includeTitle != null ? includeTitle : false;
    }

    public String separatorOrDefault() {
        return separator != null ? separator : DEFAULT_SEPARATOR;
    }

    public Integer maxTotalCharsOrDefault() {
        return maxTotalChars != null ? maxTotalChars : DEFAULT_MAX_TOTAL_CHARS;
    }
}
