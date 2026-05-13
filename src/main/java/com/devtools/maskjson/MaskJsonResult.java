package com.devtools.maskjson;

import java.util.Map;

public record MaskJsonResult(
        Map<String, Object> maskedJson,
        String maskedJsonString,
        int nodeCount,
        int depth,
        int maskedFieldCount,
        String version
) {
}
