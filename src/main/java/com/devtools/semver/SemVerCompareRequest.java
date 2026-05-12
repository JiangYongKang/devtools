package com.devtools.semver;

import java.util.List;

public record SemVerCompareRequest(
        String leftVersion,
        String rightVersion,
        Integer maxVersionLength,
        List<String> versions,
        Boolean includeBuildMetadata,
        Boolean ascending
) {
}
