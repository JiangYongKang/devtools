package com.devtools.grayrouter.api;

import com.devtools.grayrouter.RouteRequest;

import java.util.List;

public record RouteApiRequest(
        String namespace,
        String version,
        List<RouteApiItem> items
) {
    public record RouteApiItem(
            String routeKey,
            String stickyKey
    ) {}

    public List<RouteRequest> toServiceItems() {
        if (items == null) {
            return List.of();
        }
        return items.stream()
                .map(item -> new RouteRequest(
                        item.routeKey(),
                        item.stickyKey(),
                        namespace(),
                        version()
                ))
                .toList();
    }
}
