package com.devtools.grayrouter;

public record RouteResult(
        String routeKey,
        String stickyKey,
        String target,
        String reasonCode,
        String saltVersion,
        boolean whitelistTruncated,
        String errorCode,
        String errorMessage,
        int bucket
) {
    public static RouteResult success(String routeKey, String stickyKey, String target,
                                       String reasonCode, String saltVersion,
                                       boolean whitelistTruncated, int bucket) {
        return new RouteResult(routeKey, stickyKey, target, reasonCode, saltVersion,
                whitelistTruncated, null, null, bucket);
    }

    public static RouteResult error(String routeKey, String stickyKey,
                                     String errorCode, String errorMessage) {
        return new RouteResult(routeKey, stickyKey, null, null, null,
                false, errorCode, errorMessage, -1);
    }

    public static RouteResult empty(String routeKey, String stickyKey) {
        return new RouteResult(routeKey, stickyKey, null, "EMPTY_CONTEXT", null,
                false, null, null, -1);
    }
}
