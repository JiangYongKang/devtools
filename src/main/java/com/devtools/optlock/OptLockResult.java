package com.devtools.optlock;

public record OptLockResult(
        boolean success,
        String entityKey,
        Object currentVersion,
        Object expectVersion,
        Object committedVersion,
        String errorCode,
        String errorMessage
) {
    public static OptLockResult success(String entityKey, Object currentVersion, 
                                        Object expectVersion, Object committedVersion) {
        return new OptLockResult(true, entityKey, currentVersion, expectVersion, 
                committedVersion, null, null);
    }

    public static OptLockResult conflict(String entityKey, Object currentVersion, 
                                         Object expectVersion) {
        return new OptLockResult(false, entityKey, currentVersion, expectVersion, null,
                "VERSION_CONFLICT", 
                "Version conflict: current=" + versionToString(currentVersion) + 
                        ", expect=" + versionToString(expectVersion));
    }

    public static OptLockResult missingVersion(String entityKey, Object expectVersion) {
        return new OptLockResult(false, entityKey, null, expectVersion, null,
                "MISSING_VERSION", 
                "Missing version for key=" + entityKey + 
                        ", expectVersion=" + versionToString(expectVersion));
    }

    public static OptLockResult illegalVersionType(String entityKey, Object version, String context) {
        return new OptLockResult(false, entityKey, null, version, null,
                "ILLEGAL_VERSION_TYPE",
                "Illegal version type in " + context + ": " + 
                        (version == null ? "null" : version.getClass().getSimpleName()) +
                        "; allowed types: INTEGER, LONG, STRING");
    }

    public static OptLockResult payloadTooLarge(String entityKey, int actualSize, int maxSize) {
        return new OptLockResult(false, entityKey, null, null, null,
                "PAYLOAD_TOO_LARGE",
                "Entity payload exceeds maximum size: " + actualSize + " > " + maxSize);
    }

    private static String versionToString(Object version) {
        return version == null ? "null" : version.toString();
    }
}
