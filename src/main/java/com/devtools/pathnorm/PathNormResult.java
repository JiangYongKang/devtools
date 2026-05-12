package com.devtools.pathnorm;

import java.util.List;

public record PathNormResult(
        String originalPath,
        String normalizedPath,
        String displayPath,
        PathNormPlatform platform,
        boolean hasReservedName,
        boolean hasEmptySegment,
        boolean isRootEscape,
        List<String> warnings
) {
}
