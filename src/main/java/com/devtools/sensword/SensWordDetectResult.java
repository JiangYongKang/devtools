package com.devtools.sensword;

import java.util.List;

public record SensWordDetectResult(
        boolean hasHit,
        String dictVersion,
        int textByteLength,
        List<SensWordHit> hits
) {
}
