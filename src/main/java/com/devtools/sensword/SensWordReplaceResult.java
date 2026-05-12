package com.devtools.sensword;

import java.util.List;

public record SensWordReplaceResult(
        boolean hasHit,
        String dictVersion,
        int textByteLength,
        String originalText,
        String replacedText,
        List<SensWordHit> hits
) {
}
