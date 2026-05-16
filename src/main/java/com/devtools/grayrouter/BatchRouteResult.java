package com.devtools.grayrouter;

import java.util.List;

public record BatchRouteResult(
        boolean allSuccess,
        int totalCount,
        int successCount,
        int errorCount,
        List<RouteResult> results
) {
}
