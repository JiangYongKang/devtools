package com.devtools.controller.json;

import java.util.List;

public record JsonSearchApiResult(
        String query,
        String target,
        int totalMatches,
        List<String> nodePaths
) {
}
