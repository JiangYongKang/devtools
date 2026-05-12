package com.devtools.sensword;

public record SensWordApiRequest(
        String text,
        String dictVersion,
        String replaceMode,
        Character replaceChar,
        String replaceTemplate
) {

    public SensWordDetectRequest toDetectRequest() {
        return new SensWordDetectRequest(
                text,
                dictVersion
        );
    }

    public SensWordReplaceRequest toReplaceRequest() {
        SensWordReplaceMode mode = null;
        if (replaceMode != null && !replaceMode.isBlank()) {
            mode = SensWordReplaceMode.valueOf(replaceMode.trim().toUpperCase());
        }
        return new SensWordReplaceRequest(
                text,
                dictVersion,
                mode,
                replaceChar,
                replaceTemplate
        );
    }
}
