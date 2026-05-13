package com.devtools.maskjson;

import java.util.List;
import java.util.Map;

public record MaskJsonRequest(
        String inputJson,
        List<MaskRule> rules,
        List<String> whitelistPaths,
        Integer maxTreeDepth,
        Integer maxNodeCount,
        Integer maxInputBytes,
        Integer maxKeepLength,
        String defaultHashSalt,
        String defaultMaskChar
) {
    public MaskJsonRequest {
        if (rules == null) {
            rules = List.of();
        }
        if (whitelistPaths == null) {
            whitelistPaths = List.of();
        }
    }

    public MaskJsonConfig toConfig() {
        return new MaskJsonConfig(
                rules,
                whitelistPaths,
                maxTreeDepth,
                maxNodeCount,
                maxInputBytes,
                maxKeepLength,
                defaultHashSalt,
                defaultMaskChar
        );
    }
}
