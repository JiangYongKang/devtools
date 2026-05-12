package com.devtools.sensword;

import java.util.List;

public record SensWordReplaceRequest(
        String text,
        String dictVersion,
        SensWordReplaceMode replaceMode,
        Character replaceChar,
        String replaceTemplate
) {
}
