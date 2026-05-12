package com.devtools.pathnorm;

public record PathNormRequest(
        String path,
        PathNormPlatform platform,
        Boolean resolveParentReferences,
        Boolean preserveDriveCase,
        Boolean checkReservedNames
) {
    public PathNormRequest(String path) {
        this(path, null, null, null, null);
    }
}
