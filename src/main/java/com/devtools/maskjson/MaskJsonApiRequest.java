package com.devtools.maskjson;

import java.util.List;
import java.util.Map;

public record MaskJsonApiRequest(
        Map<String, Object> inputJson,
        List<MaskingRuleConfig> rules,
        List<String> whitelist,
        Integer maxDepth,
        Integer maxNodeCount,
        Integer maxInputSizeBytes
) {
}
