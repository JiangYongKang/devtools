package com.devtools.service.json;

import java.util.List;

public record JsonSearchResult(
        String query,
        JsonSearchRequest.SearchTarget target,
        int totalMatches,
        List<String> nodePaths
) {
}
