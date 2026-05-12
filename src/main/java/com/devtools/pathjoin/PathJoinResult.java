package com.devtools.pathjoin;

public record PathJoinResult(
        String result,
        PathMode mode,
        boolean hadAbsoluteOverride,
        boolean hadTrailingSlash,
        int segmentCount,
        int resultLength
) {
}
