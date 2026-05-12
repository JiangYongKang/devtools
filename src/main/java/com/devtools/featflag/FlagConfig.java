package com.devtools.featflag;

import java.util.Map;

public record FlagConfig(
        String name,
        String namespace,
        String version,
        FlagType type,
        boolean defaultValue,
        Integer rolloutPercentage,
        Map<String, Integer> variantWeights,
        Map<String, Object> variantPayloads,
        String salt
) {
    public enum FlagType {
        BOOLEAN, VARIANT
    }

    public FlagConfig {
        if (type == null) {
            throw new FeatFlagException("INVALID_CONFIG", "type cannot be null");
        }
        if (type == FlagType.VARIANT) {
            if (variantWeights == null || variantWeights.isEmpty()) {
                throw new FeatFlagException("INVALID_CONFIG", "variantWeights cannot be empty for VARIANT type");
            }
        }
    }
}
