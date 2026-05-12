package com.devtools.semver;

import java.util.List;

public record SemVerCompareResult(
        String leftVersion,
        String rightVersion,
        Integer comparison,
        boolean equal,
        boolean compatible,
        List<String> sortedVersions,
        List<VersionParseInfo> parsedVersions,
        int validCount,
        int invalidCount,
        List<InvalidVersion> invalidVersions
) {

    public record VersionParseInfo(
            int index,
            String original,
            long major,
            long minor,
            long patch,
            boolean preRelease,
            List<String> preReleaseSegments,
            String buildMetadata,
            boolean hasBuildMetadata
    ) {
    }

    public record InvalidVersion(
            int index,
            String original,
            String errorCode,
            String errorMessage
    ) {
    }
}
