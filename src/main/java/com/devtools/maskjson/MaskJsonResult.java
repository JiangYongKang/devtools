package com.devtools.maskjson;

import java.util.List;
import java.util.Map;

public record MaskJsonResult(
        String outputJson,
        int processedNodeCount,
        int maskedFieldCount,
        int whitelistedFieldCount,
        int treeDepth,
        List<String> irreversibleFields,
        Map<String, String> maskedPaths,
        boolean fullyReversible
) {
}
