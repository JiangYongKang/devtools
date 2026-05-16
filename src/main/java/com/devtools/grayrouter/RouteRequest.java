package com.devtools.grayrouter;

public record RouteRequest(
        String routeKey,
        String stickyKey,
        String namespace,
        String version
) {
}
