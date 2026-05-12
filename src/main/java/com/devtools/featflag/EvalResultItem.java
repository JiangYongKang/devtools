package com.devtools.featflag;

public record EvalResultItem(
        String flagKey,
        boolean enabled,
        String variantKey,
        Object variantPayload,
        String source,
        String version,
        boolean hasConflict,
        boolean remoteUnavailable,
        String errorCode,
        String errorMessage
) {
    public static EvalResultItem success(String flagKey, boolean enabled, String source, String version) {
        return new EvalResultItem(flagKey, enabled, null, null, source, version, false, false, null, null);
    }

    public static EvalResultItem variant(String flagKey, boolean enabled, String variantKey, Object variantPayload,
                                         String source, String version) {
        return new EvalResultItem(flagKey, enabled, variantKey, variantPayload, source, version, false, false, null, null);
    }

    public static EvalResultItem conflict(String flagKey, boolean enabled, String source, String version,
                                          boolean remoteUnavailable, String errorCode, String errorMessage) {
        return new EvalResultItem(flagKey, enabled, null, null, source, version, true, remoteUnavailable,
                errorCode, errorMessage);
    }

    public static EvalResultItem error(String flagKey, String errorCode, String errorMessage) {
        return new EvalResultItem(flagKey, false, null, null, null, null, false, false, errorCode, errorMessage);
    }
}
